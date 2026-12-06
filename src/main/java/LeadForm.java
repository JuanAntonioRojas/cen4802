//  ============================================================================
//  FILE: LeadForm.java
//
//  OVERVIEW:
//      This is the "Add Lead" page.  It does two jobs:
//
//          GET  request  = "Show me the form."   -> We send the empty form.
//          POST request  = "Here's what I typed." -> We check it, and if it's
//                                                    good, we save a new lead.
//
//      Think of it like a paper sign-up sheet at a front desk.  The clerk
//      hands you the sheet (GET), you fill it in and hand it back (POST),
//      and the clerk checks it before filing it.
//  ============================================================================

import com.sun.net.httpserver.HttpExchange;     //  One request from the browser + our reply to it.
import com.sun.net.httpserver.HttpHandler;      //  Anything that can answer a web request.

import java.io.IOException;                     //  The error for reading/writing problems.
import java.io.OutputStream;                    //  The pipe we write the reply into.
import java.nio.charset.StandardCharsets;       //  UTF-8 and friends.
import java.time.LocalDate;                     //  A calendar date.
import java.time.format.DateTimeParseException; //  The error thrown when a date can't be read.
import java.util.List;                          //  A list.
import java.util.Map;                           //  The general "dictionary" type.
import java.util.logging.Level;                 //  Log levels: INFO, WARNING, SEVERE, FINE...
import java.util.logging.Logger;                //  The diary writer.


//  This page collects a new sales lead and adds it to the in-memory CRM.
public class LeadForm implements HttpHandler {

    private static final Logger logger = Logger.getLogger(LeadForm.class.getName());       //  This page's own diary writer.
    private static final List<String> STAGES = List.of(                                    //  The ONLY stage names we accept.
            "New Lead", "Contacted", "Qualified", "Proposal Sent", "Negotiation", "Won/Closed", "Lost/Closed"
    );

    private final CRMService service;       //  Where new leads get saved.





    //  ------------------------------------------------------------------------
    //  CONSTRUCTOR: LeadForm(service)
    //
    //  WHAT IT DOES:   Remembers which CRMService to save new leads into.
    //  ------------------------------------------------------------------------
    public LeadForm(CRMService service) {
        this.service = service;
    }





    //  ------------------------------------------------------------------------
    //  handle(exchange)
    //
    //  WHAT IT DOES:
    //      The main "front desk" method.  Runs every time someone visits  /add-lead.
    //      It goes through a checklist, top to bottom:
    //
    //          1) Is the visitor on THIS computer?        No  -> 403 Forbidden
    //          2) Is the address exactly /add-lead?       No  -> 404 Not Found
    //          3) Is it a GET?                            Yes -> show the form
    //          4) Is it anything other than POST?         Yes -> 405 Not Allowed
    //          5) It's a POST: read it, check it, save it.
    //
    //  GETS:   the exchange (request + reply).
    //  ------------------------------------------------------------------------
    @Override
    public void handle(HttpExchange exchange) throws IOException {

        //  This is just a local school project, so we check the address and block requests from another computer.
        if (!HttpUtil.isLocalRequest(exchange)) {      //  Only allow visitors from THIS computer.  (The rule lives in HttpUtil.java.)
            exchange.sendResponseHeaders(403, -1);      //  403 = "Forbidden.  You're not allowed."
            exchange.close();
            return;
        }


        if (!exchange.getRequestURI().getPath().equals("/add-lead")) {     //  e.g. "/add-lead/oops" is not a real page.
            sendPage(exchange, 404, "Page not found", false);
            return;
        }

        String method = exchange.getRequestMethod();        //  "GET" or "POST" (or something else).


        if (method.equals("GET")) {                         //  GET = "please show me the form."
            logger.info("Add Lead form opened");
            sendPage(exchange, 200, "", true);              //  200 = OK.  "" = no message.  true = show the form.
            return;
        }


        if (!method.equals("POST")) {                       //  Not GET and not POST?  We don't do that.
            exchange.getResponseHeaders().set("Allow", "GET, POST");    //  Politely tell them what IS allowed.
            exchange.sendResponseHeaders(405, -1);          //  405 = "Method Not Allowed."
            exchange.close();
            return;
        }


        //  If we made it this far, the browser sent the form to us and now we can check the fields before saving.
        try {
            //  Limit the size of input we accept from this small demonstration form.
            byte[] bytes = exchange.getRequestBody().readNBytes(8193);     //  Read AT MOST 8193 bytes.  (One more than the limit, so we can tell if they went over.)
            if (bytes.length > 8192) {                                      //  8192 bytes = 8 KB.  A real form is way smaller than that.
                logger.warning("Lead rejected: form data exceeded 8 KB");
                sendPage(exchange, 413, "Form data is too large", true);   //  413 = "Too Large."
                return;
            }


            String input = new String(bytes, StandardCharsets.UTF_8);      //  Bytes -> text.  Looks like: "name=James&company=Apex&..."
            Map<String, String> fields = HttpUtil.parseForm(input);         //  Text -> dictionary: {name: James, company: Apex, ...}  (See HttpUtil.java.)


            int id = nextLeadId();                                          //  Pick the next free ID number.
            Lead lead = createLead(fields, id);                             //  Check everything and build the Lead.  (Throws an error if something is wrong.)

            service.addLead(lead);                                          //  Save it into the CRM!

            logger.info("Lead created: id=" + id + ", stage=" + lead.getStatus());
            logger.fine("Lead value=" + lead.getEstimatedValue()
                    + ", probability=" + lead.getProbability());

            sendPage(exchange, 201, "Lead #" + id + " saved successfully", false);     //  201 = "Created."  false = don't show the form again.

        }
        catch (IllegalArgumentException exception) {      //  The user typed something wrong (like a blank name).
            //  Invalid data is a warning, not a server failure.
            logger.warning("Lead rejected: " + exception.getMessage());
            sendPage(exchange, 400, exception.getMessage(), true);     //  400 = "Bad Request."  Show the error AND the form so they can try again.

        }
        catch (RuntimeException exception) {              //  Something WE didn't expect went wrong.
            //  Keep genuine unexpected failures separate from validation warnings.
            logger.log(Level.SEVERE, "Unexpected problem saving a lead", exception);   //  SEVERE = the most serious level.  Also saves the full error details.
            sendPage(exchange, 500, "An unexpected problem occurred", false);          //  500 = "Server Error."  (Our fault, not the user's.)
        }
    }





    //  ------------------------------------------------------------------------
    //  nextLeadId()
    //
    //  WHAT IT DOES:
    //      Finds the biggest ID number already in use, and adds 1. Like taking the next number at the deli counter.
    //
    //  GIVES BACK: a new ID that nobody else has.
    //  ------------------------------------------------------------------------
    private int nextLeadId() {
        int largest = 0;                                            //  Start low.
        for (Lead lead : service.getLeads()) {
            if (lead.getId() > largest) largest = lead.getId();     //  Found a bigger one?  Remember it.
        }
        return largest + 1;                                         //  One higher than the biggest.
    }





    //  ------------------------------------------------------------------------
    //  createLead(fields, id)
    //
    //  WHAT IT DOES:
    //      The "inspector."  It takes what the user typed, checks EVERY piece, and only builds a Lead if everything passes.
    //      If anything is wrong, it throws an IllegalArgumentException with a friendly message, and handle(...) shows that message to the user.
    //
    //  GETS:   the form fields (dictionary), and the new ID.
    //  GIVES BACK:  a brand new, checked Lead.
    //
    //  NOTE: getOrDefault("name", "") means "get the name, or use an empty string if it's missing."  That way we never get null.
    //  ------------------------------------------------------------------------
    static Lead createLead(Map<String, String> fields, int id) {
        String name = fields.getOrDefault("name", "").trim();           //  .trim() cuts off extra spaces at the start and end.
        String company = fields.getOrDefault("company", "").trim();
        String stage = fields.getOrDefault("stage", "").trim();

        if (name.isEmpty() || name.length() > 100) {                    //  Not blank, and not crazy long.
            throw new IllegalArgumentException("Contact name must contain 1 to 100 characters");
        }

        if (company.isEmpty() || company.length() > 100) {
            throw new IllegalArgumentException("Company must contain 1 to 100 characters");
        }

        if (!STAGES.contains(stage)) {                                  //  Must be one of OUR stage names exactly.
            throw new IllegalArgumentException("Choose a valid pipeline stage");
        }

        double value;
        int probability;

        try {
            value = Double.parseDouble(fields.getOrDefault("value", ""));               //  Text "4800.50" -> number 4800.50
            probability = Integer.parseInt(fields.getOrDefault("probability", ""));     //  Text "45" -> number 45
        }
        catch (NumberFormatException exception) {                                     //  They typed letters where a number goes.
            throw new IllegalArgumentException("Value and probability must be numbers");
        }


        if (!Double.isFinite(value) || value < 0) {                     //  isFinite blocks weird values like "Infinity" and "NaN" (not a number).
            throw new IllegalArgumentException("Estimated value must be zero or greater");
        }

        if (probability < 0 || probability > 100) {                     //  The form uses 0-100 (a percent).
            throw new IllegalArgumentException("Probability must be between 0 and 100");
        }

        LocalDate followUp = null;                                      //  Start with "no date."
        String date = fields.getOrDefault("followUp", "").trim();

        if (!date.isEmpty()) {                                          //  The date is optional, so only check it if they typed one.
            try {
                followUp = LocalDate.parse(date);                       //  Text "2026-10-26" -> a real date.
            }
            catch (DateTimeParseException exception) {
                throw new IllegalArgumentException("Use a valid follow-up date");
            }
        }

        return new Lead(id, name, company, stage, value, probability / 100.0, followUp);       //  Divide by 100.0 to turn 45 (percent) into 0.45 (decimal), which Lead expects.
    }





    //  ------------------------------------------------------------------------
    //  sendPage(exchange, status, message, showForm)
    //
    //  WHAT IT DOES:
    //      Builds the Add Lead web page and sends it to the browser.
    //          - Always adds the top part (styles, title, links).
    //          - Adds a message box IF there is a message.
    //          - Adds the form IF showForm is true, otherwise adds an "Add another lead" link.
    //
    //  GETS:
    //      status   = the HTTP code (200 OK, 400 Bad Request, etc.)
    //      message  = text to show at the top ("" means no message)
    //      showForm = true to show the form, false to hide it
    //
    //  NOTE: The """ ... """ blocks are "text blocks."  They let us write many lines of HTML exactly as they look, without \n or \" everywhere.
    //  ------------------------------------------------------------------------

    private void sendPage(HttpExchange exchange, int status,
                          String message, boolean showForm) throws IOException {

        //  Part 1: The top of the page (always included).
        StringBuilder html = new StringBuilder("""
                <!DOCTYPE html><html lang="en"><head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>SSCRM — Add Lead</title>
                <style>
                  * { box-sizing: border-box; }
                  body { background:#10151d; color:#e9eef5; font:16px Arial,sans-serif; margin:0; }
                  main { max-width:720px; margin:40px auto; padding:24px; }
                  .panel { background:#18212c; border:1px solid #2b3948; border-radius:12px; padding:22px; }
                  a { color:#a7d6ff; margin-right:14px; }
                  label { display:block; margin-top:14px; margin-bottom:5px; }
                  input, select { background:#10151d; color:#e9eef5; border:1px solid #44586e;
                                  padding:10px; border-radius:5px; width:100%; font:inherit; }
                  button { background:#3385e5; color:white; border:0; border-radius:6px;
                           padding:12px 20px; margin-top:22px; cursor:pointer; }
                  .message { background:#253246; border-radius:6px; padding:12px; margin:16px 0; }
                </style></head><body><main>
                <h1>SSCRM — Add Lead</h1>
                <p><a href="/">Dashboard</a><a href="/logs">Application Logs</a></p>
                <div class="panel">
                """);

        //  Part 2: The message box (only if there's something to say).
        if (!message.isBlank()) {
            html.append("<p class=\"message\">").append(HttpUtil.escape(message)).append("</p>");     //  Escape it, because error messages can contain what the user typed.
        }


        //  Part 3: Either the form, or a link to add another lead.
        if (showForm) {
            html.append("""
                    <form action="/add-lead" method="post" accept-charset="UTF-8">
                      <label for="name">Contact name</label>
                      <input id="name" name="name" maxlength="100" required>
                      <label for="company">Company</label>
                      <input id="company" name="company" maxlength="100" required>
                      <label for="value">Estimated value ($)</label>
                      <input id="value" name="value" type="number" min="0" step="0.01" required>
                      <label for="probability">Probability (%)</label>
                      <input id="probability" name="probability" type="number" min="0" max="100" value="50" required>
                      <label for="stage">Pipeline stage</label>

                      <select id="stage" name="stage">
                        <option>New Lead</option><option>Contacted</option><option>Qualified</option>
                        <option>Proposal Sent</option><option>Negotiation</option>
                        <option>Won/Closed</option><option>Lost/Closed</option>
                      </select>

                      <label for="followUp">Next follow-up (optional)</label>
                      <input id="followUp" name="followUp" type="date">
                      <button type="submit">Save Lead</button>
                    </form>
                    """);
            //  ^ The browser checks things too (required, min, max), but we
            //    ALSO check on the server in createLead().  Never trust the
            //    browser alone, because people can skip those checks.
        }
        else {
            html.append("<p><a href=\"/add-lead\">Add another lead</a></p>");
        }

        //  Part 4: Close the page and send it.
        html.append("</div></main></body></html>");

        byte[] response = html.toString().getBytes(StandardCharsets.UTF_8);       //  Text -> bytes.
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");     //  "This is a web page."
        exchange.getResponseHeaders().set("Cache-Control", "no-store");                    //  "Don't save a copy of this page."
        exchange.sendResponseHeaders(status, response.length);                             //  Send the status code + size first.

        try (OutputStream output = exchange.getResponseBody()) {       //  try-with-resources closes the pipe for us automatically.
            output.write(response);                                     //  Send the actual page.
        }
    }
}
