//  ============================================================================
//  FILE: ActivityLab.java
//
//  OVERVIEW:
//      This page is a "practice playground" for the logging assignment.
//      It lets you paste in LOTS of leads at once (a "bulk import"), so the
//      program does a lot of real work and writes a lot of real log entries.
//
//      It has two buttons:
//          "Import 55 demo leads"      -> adds the leads, logs each step.
//          "Run controlled SEVERE test" -> tries to read a file that doesn't
//                                          exist ON PURPOSE, so we can see a
//                                          SEVERE error show up in the logs.
//
//      Each import line looks like this (5 pieces split by "|"):
//          Name|Company|Value|Probability%|Stage
//          Demo Contact 1|Demo Company 1|1237|30|Contacted
//  ============================================================================

import com.sun.net.httpserver.HttpExchange;     //  One request from the browser + our reply.
import com.sun.net.httpserver.HttpHandler;      //  Anything that can answer a web request.

import java.io.IOException;                     //  The error for reading/writing problems.
import java.io.OutputStream;                    //  The pipe we write the reply into.
import java.nio.charset.StandardCharsets;       //  UTF-8 and friends.
import java.nio.file.Files;                     //  Tools for reading files.
import java.nio.file.Path;                      //  A file's location.
import java.util.List;                          //  A list.
import java.util.Map;                           //  A "dictionary": look up a value by its key.
import java.util.logging.Level;                 //  Log levels (INFO, WARNING, SEVERE...).
import java.util.logging.Logger;                //  The diary writer.


//  Browser-driven import of actual CRM leads, for Assignment 7 logging evidence.
public class ActivityLab implements HttpHandler {

    private static final Logger logger = Logger.getLogger(ActivityLab.class.getName());    //  This page's diary writer.
    private final CRMService service;       //  Where imported leads get saved.
    private final DemoLogin login;          //  Used to double-check the visitor is signed in.





    //  ------------------------------------------------------------------------
    //  CONSTRUCTOR: ActivityLab(service, login)
    //
    //  WHAT IT DOES:   Remembers the CRM (to save leads) and the login checker (to make sure the visitor is signed in).
    //  ------------------------------------------------------------------------
    public ActivityLab(CRMService service, DemoLogin login) {
        this.service = service;
        this.login = login;
    }





    //  ------------------------------------------------------------------------
    //  handle(exchange)
    //
    //  WHAT IT DOES:
    //      The main method for /activity-lab.  It's a long checklist:
    //
    //          SAFETY CHECKS
    //            1) Visitor on this computer?            No -> 403
    //            2) Address exactly /activity-lab?       No -> 404
    //            3) Signed in?                           No -> 401
    //            4) GET?                                 Yes -> show the form
    //            5) Not POST?                            Yes -> 405
    //            6) Body bigger than 16 KB?              Yes -> 413
    //
    //          READ THE FORM
    //            7) Pull out "data" (the lead lines) and "action" (which button).
    //
    //          DO THE WORK
    //            8) action = "diagnostic" -> run the on-purpose SEVERE test.
    //            9) action = "import"     -> add each line as a lead.
    //
    //  GETS:           the exchange (request + reply).
    //  ------------------------------------------------------------------------
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!HttpUtil.isLocalRequest(exchange)) {      //  Only allow visitors from THIS computer.  (The rule lives in HttpUtil.java.)
            exchange.sendResponseHeaders(403, -1);      //  403 = Forbidden.
            exchange.close();
            return;
        }

        if (!exchange.getRequestURI().getPath().equals("/activity-lab")) {
            send(exchange, 404, "Page not found", false);       //  404 = Not Found.
            return;
        }

        if (!login.isSignedIn(exchange)) {      //  A second lock on the door.  (Main's requireLogin already checks this too, so this is "belt AND suspenders.")
            logger.warning("Activity Lab access denied: no active demo session");
            send(exchange, 401, "Please <a href='/login'>sign in</a> first.", false);     //  401 = "Unauthorized.  Please sign in."
            return;
        }

        if (exchange.getRequestMethod().equals("GET")) {        //  GET = "show me the page."
            logger.info("Activity Lab form opened");
            send(exchange, 200, "Enter or edit leads, then import. The application processes each lead.", true);      //  true = show the form.
            return;
        }

        if (!exchange.getRequestMethod().equals("POST")) {      //  Only GET and POST are allowed.
            exchange.getResponseHeaders().set("Allow", "GET, POST");
            send(exchange, 405, "Method not allowed", false);
            return;
        }

        //  ---- It's a POST.  Read what the browser sent. ----
        byte[] bytes = exchange.getRequestBody().readNBytes(16385);     //  Read one byte MORE than the limit, so we can tell if they went over.
        if (bytes.length > 16384) {                                     //  16384 bytes = 16 KB.
            logger.warning("Activity import rejected: body exceeded 16 KB");
            send(exchange, 413, "Import input too large", false);       //  413 = Too Large.
            return;
        }

        String body = new String(bytes, StandardCharsets.UTF_8);        //  Bytes -> text.
        String data;                    //  Will hold the big box of lead lines.
        String action;                  //  Which button was clicked.
        try {
            Map<String, String> fields = HttpUtil.parseForm(body);      //  "action=import&data=..." -> {action: import, data: ...}  (See HttpUtil.java.)
            data = fields.getOrDefault("data", "");                     //  The lead lines, or "" if the box was missing.
            action = fields.getOrDefault("action", "import");           //  No button name sent?  Default is "import."
        }
        catch (IllegalArgumentException ex) {                         //  URLDecoder throws this if the text is garbled (like a broken "%" code).
            logger.warning("Malformed import request rejected");
            send(exchange, 400, "Malformed import request", false);     //  400 = Bad Request.
            return;
        }

        //  ---- Button #2: the on-purpose SEVERE test. ----
        if (action.equals("diagnostic")) {
            try {
                //  This deliberately tries a missing file, only so we can see how a real error gets recorded in the log.
                Files.readString(Path.of("sscrm-nonexistent-diagnostic-fixture.txt"));     //  This file does NOT exist, so this line will fail (that's the point!).
                logger.info("Optional diagnostic file was available");                     //  Only runs if somebody actually created that file.
                send(exchange, 200, "Diagnostic file unexpectedly exists", false);
            }
            catch (IOException exception) {                                              //  We land here when the file is missing (the normal case).
                logger.log(Level.SEVERE, "Controlled diagnostic file read failed", exception);     //  Write a SEVERE entry, with the full error details attached.
                send(exchange, 200, "Controlled failure recorded as SEVERE. Check the Logs page.", false);
            }
            return;
        }

        if (!action.equals("import")) { send(exchange, 400, "Unknown action", false); return; }       //  Not "diagnostic" and not "import"?  We don't know that button.

        //  ---- Button #1: the import. ----
        String[] rows = data.split("\\R");      //  "\\R" means "any kind of line break."  So: one row per line.
        if (rows.length > 65) {                 //  Safety limit: no more than 65 lines at once.
            logger.warning("Import rejected: more than 65 lead rows");
            send(exchange, 400, "Limit the import to 65 leads", false);
            return;
        }


        int nextId = 1;

        for (Lead existing : service.getLeads()) {      //  Find the next free ID number (biggest ID + 1).
            if (existing.getId() >= nextId) nextId = existing.getId() + 1;
        }

        int created = 0;        //  How many lines worked.

        int rejected = 0;       //  How many lines failed.

        logger.info("CRM import requested: " + rows.length + " rows");


        for (int i = 0; i < rows.length; i++) {         //  Go through every line, one at a time.
            String row = rows[i].trim();
            if (row.isEmpty()) continue;                //  Blank line?  Skip it.  (It doesn't count as created OR rejected.)

            try {
                String[] cols = row.split("\\|", -1);   //  Split on "|".  The backslashes are needed because "|" is special in regex.  -1 keeps empty pieces at the end.
                if (cols.length != 5) throw new IllegalArgumentException("expected five fields");     //  Must be exactly 5 pieces.
                String name = cols[0].trim();           //  Piece 1: name.
                String company = cols[1].trim();        //  Piece 2: company.
                String stage = cols[4].trim();          //  Piece 5: stage.  (Pieces 3 and 4 are numbers, handled below.)
                if (name.isBlank() || company.isBlank() || name.length() > 100 || company.length() > 100) {
                    throw new IllegalArgumentException("missing or overlong name/company");
                }
                if (!List.of("New Lead", "Contacted", "Qualified", "Proposal Sent", "Negotiation").contains(stage)) {     //  Imports can only be OPEN stages (no Won/Lost).
                    throw new IllegalArgumentException("unknown stage");
                }
                double value = Double.parseDouble(cols[2].trim());      //  Piece 3: dollars.  Throws NumberFormatException if it's not a number.
                int chance = Integer.parseInt(cols[3].trim());          //  Piece 4: percent chance.
                if (!Double.isFinite(value) || value < 0 || chance < 0 || chance > 100) {
                    throw new IllegalArgumentException("value or probability outside allowed range");
                }
                Lead lead = new Lead(nextId++, name, company, stage, value, chance / 100.0, null);      //  nextId++ = "use this number, THEN add 1 for next time."  No follow-up date.
                service.addLead(lead);          //  Save it!
                created++;

                //  Each accepted row is saved as a lead, and the totals are calculated again so the dashboard stays current.
                logger.info("Lead created: id=" + lead.getId() + ", stage=" + lead.getStatus()
                        + ", estimatedValue=" + lead.getEstimatedValue());
                BusinessMetrics metrics = BusinessMetrics.from(service);        //  Re-take the scoreboard snapshot after each new lead.
                logger.info("Pipeline recalculated after lead " + lead.getId()
                        + ": active=" + metrics.getActiveOpportunities()
                        + ", total=" + metrics.getTotalPipelineValue()
                        + ", weighted=" + metrics.getWeightedPipelineValue());
                logger.fine("Lead diagnostic: id=" + lead.getId() + ", probability=" + lead.getProbability());
            }
            catch (IllegalArgumentException ex) {         //  A bad line.  (NumberFormatException is a kind of IllegalArgumentException, so bad numbers land here too.)
                rejected++;
                logger.warning("Import row " + (i + 1) + " rejected: " + ex.getMessage());     //  i + 1 because people count lines from 1, not 0.
            }
            catch (RuntimeException ex) {                 //  Something nobody expected.
                rejected++;
                logger.log(Level.SEVERE, "Unexpected error importing row " + (i + 1), ex);
            }
        }
        logger.info("CRM import completed: created=" + created + ", rejected=" + rejected);
        send(exchange, 200, "Imported " + created + " leads; " + rejected
                + " rejected. This updated the CRM in memory and recorded actual operations in sscrm.log."
                + " <a href='/logs'>Review Logs</a>", false);      //  Show the final report card.
    }





    //  ------------------------------------------------------------------------
    //  samples()
    //
    //  WHAT IT DOES:
    //      Makes 55 lines of fake leads to pre-fill the big text box, so you don't have to type them yourself.
    //      It uses simple math so every line is a little different:
    //          amount      = 1200 + (i x 37)          -> 1237, 1274, 1311...
    //          probability = 20 + (i % 7) x 10        -> cycles 30, 40 ... 80, 20, 30...
    //          stage       = stages[i % 5]            -> cycles through the 5 stages
    //
    //      "%" is the remainder ("modulo").  7 % 5 = 2.  It's great for "go around in a circle" patterns.
    //
    //  GIVES BACK:     all 55 lines as one String.
    //  ------------------------------------------------------------------------

    private static String samples() {
        StringBuilder text = new StringBuilder();
        String[] stages = {"New Lead", "Contacted", "Qualified", "Proposal Sent", "Negotiation"};

        for (int i = 1; i <= 55; i++) {                     //  Count from 1 to 55.
            int amount = 1200 + i * 37;
            int probability = 20 + (i % 7) * 10;
            text.append("Demo Contact ").append(i).append("|Demo Company ").append(i)
                .append('|').append(amount).append('|').append(probability).append('|')
                .append(stages[i % stages.length]).append('\n');        //  '\n' = start a new line.
        }
        return text.toString();
    }





    //  ------------------------------------------------------------------------
    //  send(exchange, code, message, showForm)
    //
    //  WHAT IT DOES:
    //      Builds the Activity Lab web page and sends it to the browser.
    //          - The top part (styles, title, links) is always included.
    //          - Then the message.
    //          - Then, if showForm is true: the big text box and the buttons.
    //
    //  CAREFUL:
    //      The message is NOT escaped, on purpose, because some messages contain real links like <a href='/logs'>.
    //      That's only safe because every message is written by US in the code, never typed by a user.
    //
    //  GETS:  the HTTP code, the message, and whether to show the form.
    //  ------------------------------------------------------------------------
    private static void send(HttpExchange exchange, int code, String message, boolean showForm) throws IOException {

        StringBuilder html = new StringBuilder("""
                <!doctype html><html lang='en'><head><meta charset='utf-8'>
                <title>SSCRM Activity Lab</title>
                
                <style>
                body{background:#10151d;color:#e9eef5;font:15px Arial,sans-serif;padding:24px}
                main{max-width:850px;margin:auto}a{color:#a7d6ff}textarea{width:100%;height:360px;
                background:#18212c;color:#e9eef5;border:1px solid #44586e;padding:12px;box-sizing:border-box}
                button{background:#3385e5;color:white;border:0;padding:12px 18px;margin:10px 8px 10px 0;cursor:pointer}
                .panel{background:#18212c;border:1px solid #2b3948;border-radius:12px;padding:20px}
                </style>
                
                </head>
                <body>
                <main>
                <h1>SSCRM — Activity Lab</h1>
                <p><a href='/'>Dashboard</a> · <a href='/logs'>View Logs</a></p>
                <div class='panel'><p>""");

        html.append(message).append("</p>");        //  The message goes inside the <p> that the text block left open.

        if (showForm) {
            html.append("""
                    <p>Each line is <code>Name|Company|Value|Probability%|Stage</code>.
                    These 55 editable demo leads generate real CRM operations and more than 100 INFO log entries.</p>
                    
                    <form method='post' action='/activity-lab'>
                    <input type='hidden' name='action' value='import'>
                    <textarea name='data' aria-label='Lead import rows'>""");
            //  ^ The hidden input tells the server WHICH button was pressed ("import").

            html.append(HttpUtil.escape(samples()));         //  Fill the text box with the 55 fake leads.  (Escaped, so it's just text.)

            html.append("""
                    </textarea><button type='submit'>Import 55 demo leads</button></form>
                    <form method='post' action='/activity-lab'>
                    
                    <input type='hidden' name='action' value='diagnostic'>
                    <button type='submit'>Run controlled SEVERE test</button></form>
                    <form method='post' action='/logout'><button type='submit'>Sign out</button></form>
                    """);
            //  ^ Three separate forms = three separate buttons, each sending a different "action."
        }

        html.append("</div></main></body></html>");


        byte[] bytes = html.toString().getBytes(StandardCharsets.UTF_8);       //  Text -> bytes.
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");        //  Don't save a copy of this page.
        exchange.sendResponseHeaders(code, bytes.length);

        try (OutputStream out = exchange.getResponseBody()) { out.write(bytes); }      //  Send it, and auto-close the pipe.
    }
}
