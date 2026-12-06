//  ============================================================================
//  FILE: HealthPage.java                                  (added for the Final Project)
//
//  OVERVIEW:
//      Answers  GET /health  with a short JSON report, like this:
//
//          {"status":"UP","version":"b14-a1b2c3d","environment":"staging",
//           "uptimeSeconds":125,"leads":7,"heapUsedMb":38,"heapMaxMb":192}
//
//      WHO READS IT?
//          - The pipeline's smoke test, after every deployment, to decide
//            "is this release healthy enough to promote (or keep)?"
//          - People, to see at a glance WHICH version runs in staging and production.
//
//      WHY NO LOGIN?
//          Machines (the smoke test, a monitor) must be able to read it without a password.
//          It still follows the same "this computer only" rule as every other page,
//          and it never shows customer names or money, only counts and versions.
//
//      "UP" vs "DOWN":
//          The page does a real self-check: it runs the same calculations the dashboard
//          runs.  If they crash, the release is broken even though the server answers,
//          so the page says DOWN with status 503 ("Service Unavailable").
//  ============================================================================

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;     //  Java's built-in "gauges": memory, uptime, threads...
import java.lang.management.MemoryUsage;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.logging.Level;
import java.util.logging.Logger;


public class HealthPage implements HttpHandler {

    private static final Logger logger = Logger.getLogger(HealthPage.class.getName());

    //  Which build of SSCRM is this?  The Dockerfile bakes it into the image (SSCRM_VERSION),
    //  so the version travels WITH the image from staging to production.
    //  Running in IntelliJ, nothing is set, so it says "dev".
    static final String VERSION = Main.setting("SSCRM_VERSION", "dev");

    //  Where is it running?  Terraform sets this per environment: "staging" or "prod".
    static final String ENVIRONMENT = Main.setting("SSCRM_ENVIRONMENT", "local");

    private final CRMService service;


    HealthPage(CRMService service) {
        this.service = service;
    }





    //  ------------------------------------------------------------------------
    //  Result
    //
    //  WHAT IT IS:
    //      The answer of one self-check: healthy or not, plus a short reason.
    //      "record" = a tiny class that only carries data (Java writes the getters for us).
    //  ------------------------------------------------------------------------
    record Result(boolean up, String detail) { }





    //  ------------------------------------------------------------------------
    //  check(service, today)
    //
    //  WHAT IT DOES:
    //      Runs the same work the dashboard does (metrics, pipeline health, Needs Action).
    //      If any of it throws an error, the release is NOT healthy.
    //
    //  Kept separate from handle(...) so a unit test can call it without a real web request.
    //  ------------------------------------------------------------------------
    static Result check(CRMService service, LocalDate today) {
        try {
            BusinessMetrics.from(service);
            service.pipelineHealth(today);
            service.needsAction(today, 5);
            DashboardPage.renderDashboard(service, today);      //  The full page, exactly as a visitor would get it.
            return new Result(true, "dashboard self-check passed");
        }
        catch (RuntimeException error) {
            return new Result(false, error.getClass().getSimpleName() + ": " + error.getMessage());
        }
    }





    //  ------------------------------------------------------------------------
    //  handle(exchange)
    //
    //  WHAT IT DOES:
    //      Runs the self-check, adds a few gauges, and sends the JSON.
    //      200 = UP (healthy),  503 = DOWN (broken).
    //  ------------------------------------------------------------------------
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!HttpUtil.isLocalRequest(exchange)) {      //  Same "this computer only" rule as every other page.
            exchange.sendResponseHeaders(403, -1);
            exchange.close();
            return;
        }

        Result result = check(service, LocalDate.now());
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        long uptimeSeconds = ManagementFactory.getRuntimeMXBean().getUptime() / 1000;

        String json = "{"
                + "\"status\":\"" + (result.up() ? "UP" : "DOWN") + "\","
                + "\"version\":\"" + jsonSafe(VERSION) + "\","
                + "\"environment\":\"" + jsonSafe(ENVIRONMENT) + "\","
                + "\"uptimeSeconds\":" + uptimeSeconds + ","
                + "\"leads\":" + service.getLeads().size() + ","
                + "\"heapUsedMb\":" + heap.getUsed() / (1024 * 1024) + ","
                + "\"heapMaxMb\":" + heap.getMax() / (1024 * 1024) + ","
                + "\"detail\":\"" + jsonSafe(result.detail()) + "\""
                + "}";

        if (result.up()) {
            logger.fine("Health check UP");                                     //  FINE: every few seconds would flood INFO.
        } else {
            logger.log(Level.SEVERE, "Health check DOWN: " + result.detail());  //  A broken release is always worth a SEVERE line.
        }

        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(result.up() ? 200 : 503, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }





    //  ------------------------------------------------------------------------
    //  jsonSafe(text)
    //
    //  WHAT IT DOES:
    //      Makes text safe to put between JSON quotes: a stray " or \ would break the JSON.
    //  ------------------------------------------------------------------------
    static String jsonSafe(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }
}
