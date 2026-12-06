//  SSCRM application entry point and HTTP request handling.
//  Starts logging, builds the in-memory CRM, registers routes, and serves the dashboard.
//  Dashboard HTML and CSS are defined separately in DashboardPage.java.

import com.sun.net.httpserver.HttpExchange;     //  One "conversation" with the browser: the request coming in + the response going out.
import com.sun.net.httpserver.HttpHandler;      //  Anything that knows how to answer a web request.
import com.sun.net.httpserver.HttpServer;       //  Java's small built-in web server.

import java.io.IOException;                     //  The error Java throws when reading/writing data goes wrong.
import java.io.OutputStream;                    //  A "pipe" we push bytes into, to send them to the browser.
import java.net.InetSocketAddress;              //  An address + port number (like 127.0.0.1 : 8080).
import java.net.InetAddress;                    //  Just the address part (like 127.0.0.1).
import java.nio.charset.StandardCharsets;       //  Text encodings, like UTF-8.
import java.time.LocalDate;                     //  A calendar date.
import java.util.ArrayList;                     //  A growable list.
import java.util.List;                          //  The general list type.

import java.util.logging.Logger;                //  Writes messages into the program's log (its diary).
import java.io.InputStream;                     //  A "pipe" we read bytes from (used to read the logging settings file).
import java.util.logging.LogManager;            //  The boss of all Loggers.  It reads the logging settings.
import java.util.logging.Level;                 //  Log levels: INFO, WARNING, SEVERE, FINE...
import java.util.logging.Handler;               //  Where log messages go (the console, the log file).






public class Main {

    //  ------------------------------------------------------------------------
    //  WHAT IT DOES:
    //      THE starting point.  When you run the program, Java looks for this exact method and runs it first.
    //      It sets everything up and then starts the web server.
    //
    //  GETS:           "args" = extra words typed after the run command (not used here).
    //  GIVES BACK:     nothing.
    //  "throws IOException" = "this method might hit a reading/writing error, and it's not going to handle it itself."
    //  ------------------------------------------------------------------------

    public static void main(String[] args) throws IOException {

        //  First we read logging.properties so the program knows which messages should go to the screen and log file.
        //  "try ( ... )" is called try-with-resources.
        //  It automatically closes the file for us when we're done, even if something goes wrong.
        try (InputStream config = Main.class.getResourceAsStream("/logging.properties")) {     //  Look for the settings file packed inside the program.

            if (config == null) { throw new IOException("logging.properties not found"); }     //  No settings file?  Stop the program with a clear message.

            LogManager.getLogManager().readConfiguration(config);       //  Hand the settings to the logging boss.
        }

        //  Optional: SSCRM_LOG_LEVEL (like INFO or FINE) overrides the level in logging.properties.
        //  Terraform sets it for the container, so the log level can change without rebuilding the program.
        String logLevel = setting("SSCRM_LOG_LEVEL", "");
        if (!logLevel.isBlank()) {
            Level chosen = Level.parse(logLevel.trim().toUpperCase());     //  A misspelled level stops the program right here, with a clear error.
            Logger root = Logger.getLogger("");                             //  "" = the root logger, the parent of every other logger.
            root.setLevel(chosen);
            for (Handler handler : root.getHandlers()) handler.setLevel(chosen);      //  The console and the log file both follow the new level.
        }

        logger.info("SSCRM logging configuration loaded");      //  First diary entry: "logging is ready."


        //  These are our starter customers, so the dashboard has something to display before we add more leads.
        CRMService crmService = new CRMService(sampleLeads(LocalDate.now()));       //  LocalDate.now() = today's date.

        //  Where the server listens.  Running normally, nothing is set, so it's 127.0.0.1:8080 like always.
        //  Inside Docker, Terraform sets SSCRM_BIND_ADDRESS=0.0.0.0 ("every network card in the container"),
        //  because 127.0.0.1 inside a container can't be reached from outside it.
        String bindAddress = setting("SSCRM_BIND_ADDRESS", "127.0.0.1");
        //Planting a bug:
        // int port = Integer.parseInt(setting("SSCRM_PORT", "8080"));
        int port = 8090;   // DEMO ONLY: hardcoded while testing locally. This is a classic "works on my machine" mistake. The app now ignores the port Terraform gives it.

        //  Java's small built-in HTTP server is enough for this class project, for now.
        //  The last 0 means "use the default waiting line size."
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName(bindAddress), port), 0);


        //  Local demo login and genuine CRM activity logging.
        //  createContext(address, handler) = "when someone visits THIS address, let THIS object answer."
        DemoLogin login = new DemoLogin();                  //  ONE login object, shared by every page, so they all agree on who is signed in.
        server.createContext("/login", login);              //  The login page.  Anyone can see it (that's how you sign in!).
        server.createContext("/logout", login);             //  The same object also handles signing out.
        //  The login page is public locally; all CRM pages require an active demo session.
        server.createContext("/activity-lab", requireLogin(login, new ActivityLab(crmService, login)));       //  requireLogin(...) = a security guard in front of the page.

        //  Opening localhost:8080 now redirects to the login form until signed in.
        server.createContext("/", requireLogin(login, new CRMHandler(crmService)));      //  "/" = the home page (the dashboard).  It also catches any address not listed here.
        server.createContext("/logs", requireLogin(login, new LogPage()));               //  The log viewer page.
        server.createContext("/add-lead", requireLogin(login, new LeadForm(crmService)));      //  The "add a new lead" form.

        //  Final Project: the health report for the pipeline's smoke test and for monitoring.
        //  No login on purpose (machines read it), but it shows only counts and versions, never customer data.
        server.createContext("/health", new HealthPage(crmService));




        server.setExecutor(null);       //  null = "use the default way of running requests" (one at a time, simple).

        logger.info("SSCRM version " + HealthPage.VERSION + " starting in environment: " + HealthPage.ENVIRONMENT);
        System.out.println("SSCRM server started on " + bindAddress + ":" + port);
        System.out.println("Demo login: username demo, password Abracadabra (LOCAL ONLY)");
        server.start();                 //  Open the doors!  The server now waits for visitors.
    }





    //  ------------------------------------------------------------------------
    //  requireLogin(login, page)
    //
    //  WHAT IT DOES:
    //      Puts a "security guard" in front of a page.
    //      When someone tries to visit:
    //          - Not signed in?  The guard sends them to /login.
    //          - Signed in?      The guard steps aside and lets the real page answer.
    //
    //  GETS:           the login checker, and the page to protect.
    //  GIVES BACK:     a NEW handler (the guard + the page together).
    //
    //  "exchange -> { ... }" is a lambda: a quick, nameless mini-method.
    //  ------------------------------------------------------------------------

    //  Keep the existing handlers unchanged, but require a signed-in demo user.

    private static HttpHandler requireLogin(DemoLogin login, HttpHandler page) {
        return exchange -> {
            if (!login.isSignedIn(exchange)) {                                      //  "!" means NOT.  So: "if NOT signed in..."
                exchange.getResponseHeaders().set("Location", "/login");            //  "Go over there instead."
                exchange.getResponseHeaders().set("Cache-Control", "no-store");     //  "Browser, don't save a copy of this answer."
                exchange.sendResponseHeaders(303, -1);                              //  303 = "See Other" (a redirect).  -1 = no page body.
                exchange.close();
                return;                                                             //  Stop here.  The real page never runs.
            }

            page.handle(exchange);      //  Signed in!  Let the real page do its job.
        };
    }





    //  ------------------------------------------------------------------------
    //  setting(name, fallback)
    //
    //  WHAT IT DOES:
    //      Reads one environment variable.  An environment variable is a named setting handed to a program when it starts.
    //      Docker (through Terraform) uses them to configure SSCRM without changing the code.
    //
    //  GIVES BACK:     the variable's value, or the fallback if it isn't set (or is blank).
    //  ------------------------------------------------------------------------
    static String setting(String name, String fallback) {
        String value = System.getenv(name);
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }





    //  ------------------------------------------------------------------------
    //  sampleLeads(today)
    //
    //  WHAT IT DOES:
    //      Makes 7 pretend customers so the dashboard isn't empty when the
    //      program starts.  The follow-up dates are based on "today," so the
    //      demo always has some late ones, some due today, and some later.
    //
    //  GETS:           today's date.
    //  GIVES BACK:     a list of 7 Lead objects.
    //  ------------------------------------------------------------------------

    static List<Lead> sampleLeads(LocalDate today) {
        List<Lead> leads = new ArrayList<>();

        //  These are demo records so the page always has something useful to show.
        //  Order of values: id, name, company, stage, dollars, chance (0 to 1), follow-up date.
        leads.add(new Lead(1, "James Smith", "Apex Solutions", "Negotiation", 130_000, 0.80, today.minusDays(2)));       //  2 days LATE.
        leads.add(new Lead(2, "Maria Johnson", "BlueSky Media", "Proposal Sent", 95_000, 0.60, today.minusDays(1)));    //  1 day LATE.
        leads.add(new Lead(3, "Patricia Garcia", "Falcon Security", "Negotiation", 72_000, 0.80, today));               //  Due TODAY.
        leads.add(new Lead(4, "David Williams", "Cedar Logistics", "Qualified", 4_800, 0.45, today));                   //  Due TODAY.
        leads.add(new Lead(5, "Linda Brown", "Delta Manufacturing", "Contacted", 850, 0.25, today.plusDays(2)));        //  Due in 2 days.
        leads.add(new Lead(6, "Betty Martin", "Titan Auto", "Won/Closed", 3_800, 1.00, null));                          //  WON.  No follow-up needed.
        leads.add(new Lead(7, "Mark Thompson", "Willow Care", "Lost/Closed", 1_200, 0.00, null));                       //  LOST.  No follow-up needed.

        return leads;
    }





    //  Keeps existing tests and callers compatible with the earlier version.
    static String renderDashboard(CRMService service, LocalDate today) {
        return DashboardPage.renderDashboard(service, today);
    }





    //  ========================================================================
    //  INNER CLASS: CRMHandler
    //
    //  WHAT IT IS:
    //      The object that answers when someone visits the home page "/".
    //      It's the waiter: it takes the browser's order, asks the kitchen (renderDashboard) to cook the page, and carries it back.
    //  ========================================================================

    //  This is the small bridge between the browser and the Java code.

    static class CRMHandler implements HttpHandler {        //  "implements HttpHandler" = "I promise to have a handle(...) method."
        private final CRMService service;





        //  --------------------------------------------------------------------
        //  CONSTRUCTOR: CRMHandler(service)
        //
        //  WHAT IT DOES:   Remembers which CRMService to use for the dashboard.
        //  --------------------------------------------------------------------
        CRMHandler(CRMService service) {
            this.service = service;
        }





        //  --------------------------------------------------------------------
        //  handle(exchange)
        //
        //  WHAT IT DOES:
        //      Runs every time the browser asks for the home page.
        //          1) Writes a diary entry about the visit.
        //          2) If the address isn't "/" (or the little tab icon), say 404 "not found."
        //          3) Otherwise build the dashboard and send it back.
        //
        //  GETS:           the "exchange" (the browser's request + our reply).
        //  "@Override" = "I'm filling in the method that HttpHandler asked for."
        //  --------------------------------------------------------------------

        @Override
        public void handle(HttpExchange exchange) throws IOException {


            logger.info("HTTP request received: "
                    + exchange.getRequestMethod()               //  GET or POST.
                    + " "
                    + exchange.getRequestURI().getPath());      //  The address they asked for, like "/".


            //  Check whether the requested page exists.
            String path = exchange.getRequestURI().getPath();

            if (!path.equals("/") && !path.equals("/favicon.ico")) {       //  "&&" means AND.  So: "not the home page AND not the tab icon."

                logger.warning("Page not found: " + path);

                exchange.sendResponseHeaders(404, -1);      //  404 = "Not Found."  -1 = no page body.
                exchange.close();

                return;
            }



            String page = renderDashboard(service, LocalDate.now());        //  Cook the whole page.
            byte[] response = page.getBytes(StandardCharsets.UTF_8);        //  Computers send BYTES, not letters.  UTF-8 is the "alphabet" used to convert.

            logger.fine("Dashboard HTML generated. Size: "
                    + response.length + " bytes");                          //  FINE = a small, extra-detailed diary note.

            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");     //  Tell the browser: "this is a web page, in UTF-8."
            exchange.sendResponseHeaders(200, response.length);            //  200 = "OK!"  Also tell it how many bytes are coming.

            OutputStream output = exchange.getResponseBody();       //  Grab the pipe to the browser...
            output.write(response);                                 //  ...push the page through it...
            output.close();                                         //  ...and close the pipe so the browser knows we're done.
        }
    }









    //  The diary writer for this file.  It's declared down here at the bottom, but because it's "static,"
    //      Java sets it up BEFORE main() ever runs, so main() can safely use it at the top.
    private static final Logger logger =
            Logger.getLogger(Main.class.getName());
}
