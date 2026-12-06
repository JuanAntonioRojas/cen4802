//  This file makes the dashboard page by putting together the headings, totals, buttons, and lead information.
//  This class makes the HTML and CSS for the page; Main handles the web requests and the server itself.

import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

public class DashboardPage {

    //  Deal stages in the order used by the dashboard's stage selectors.
    private static final List<String> PIPELINE_STAGES = List.of(
            "New Lead", "Contacted", "Qualified", "Proposal Sent",
            "Negotiation", "Won/Closed", "Lost/Closed"
    );



    //  ------------------------------------------------------------------------
    //  renderDashboard(service, today)
    //
    //  WHAT IT DOES:
    //      Builds the WHOLE dashboard web page, one section at a time, like stacking LEGO bricks:
    //      top of page -> header -> numbers -> health -> to-do list -> big table -> bottom of page.
    //
    //  GETS:   the CRM service, and today's date.
    //  GIVES BACK:  the finished page as one long String of HTML.
    //
    //  StringBuilder = a String you can keep adding to, quickly.
    //  ------------------------------------------------------------------------

    static String renderDashboard(CRMService service, LocalDate today) {
        BusinessMetrics metrics = BusinessMetrics.from(service);                    //  Take the scoreboard snapshot.
        List<CRMService.ActionItem> actions = service.needsAction(today, 5);        //  Get the top 5 to-do items.
        NumberFormat money = NumberFormat.getCurrencyInstance(Locale.US);           //  A helper that formats numbers as US dollars.
        StringBuilder html = new StringBuilder();                                   //  The empty "page" we will fill up.

        addPageStart(html);                                     //  Brick 1: <html>, <head>, and all the CSS styles.
        addHeader(html);                                        //  Brick 2: title and the navigation buttons.
        addMetrics(html, metrics, money);                       //  Brick 3: the four number cards.

        addPipelineHealth(html, service.pipelineHealth(today)); //  Brick 4: the green/yellow/red health word.
        addNeedsAction(html, actions, money);                   //  Brick 5: the "Needs Action" list.
        addSalesFunnel(html, service, money);                   //  Brick 6: the big table of every lead.
        addPageEnd(html);                                       //  Brick 7: close the page.

        return html.toString();     //  Turn the builder into a normal String and hand it back.
    }





    //  ------------------------------------------------------------------------
    //  addPageStart(html)
    //
    //  WHAT IT DOES:
    //      Writes the beginning of the web page: the <head> section and all the CSS.
    //      CSS is the "clothing" of a web page: colors, fonts, spacing, sizes.
    //
    //  GETS:  the StringBuilder to add onto.
    //  GIVES BACK:   nothing (it adds straight into the builder).
    //
    //  NOTE: \" inside a Java String means "a real quote mark here."
    //  ------------------------------------------------------------------------

    private static void addPageStart(StringBuilder html) {
        //  Keeping the CSS here makes this little project easy to package as one JAR.
        html.append("<!DOCTYPE html><html><head>");                                                 //  "This is a modern web page."
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">");    //  Makes the page fit on phones.
        html.append("<title>SSCRM - Today</title>");                                                //  The text on the browser tab.

        html.append("<style>");                                                                     //  CSS starts here.
        html.append("*{box-sizing:border-box}");
        html.append("body{font-family:Arial,sans-serif;margin:0;background:#10151d;color:#e9eef5}");    //  Dark background, light text.
        html.append("main{max-width:1100px;margin:auto;padding:28px}");                                 //  Keep the content centered and not too wide.
        html.append(".muted{color:#9aa8b8}");                                                           //  Grayish text for less-important stuff.
        html.append(".grid{display:grid;grid-template-columns:repeat(4,1fr);gap:14px}");                //  4 equal columns (for the 4 number cards).

        html.append(".card,.panel{background:#18212c;border:1px solid #2b3948;border-radius:12px;padding:16px}");
        html.append(".value{font-size:1.55rem;font-weight:700;margin-top:8px}");                        //  Big bold numbers.
        html.append(".priority{display:grid;grid-template-columns:1.5fr 1fr 1fr .7fr;gap:10px;padding:12px 0;border-bottom:1px solid #2b3948}");      //  The 4 columns of a "Needs Action" row.
        html.append("table{border-collapse:collapse;width:100%;background:#18212c;margin-top:18px}");
        html.append("th,td{padding:11px;border:1px solid #2b3948;text-align:left}");
        html.append("th{background:#223044}");
        html.append("select{background:#10151d;color:#e9eef5;border:1px solid #44586e;border-radius:5px;padding:6px}");
        html.append("h1{margin-bottom:4px}h2{margin-top:0}.score{font-weight:700}.action{color:#b8d9ff}");


        //  Keep the two most-used actions easy to find near the page heading.
        html.append(".nav-actions{display:flex;gap:10px;flex-wrap:wrap;margin:18px 0 24px}");
        html.append(".nav-button{display:inline-block;text-decoration:none;padding:11px 17px;border-radius:7px;font-weight:700}");
        html.append(".nav-primary{background:#3385e5;color:#fff}");                                     //  The bright blue "main" button.
        html.append(".nav-secondary{background:#223044;color:#b8d9ff;border:1px solid #44586e}");       //  The quieter buttons.
        html.append(".nav-button:hover{filter:brightness(1.15)}");                                      //  Glow a little when the mouse is over it.
        html.append(".nav-button:focus-visible{outline:2px solid #8fc8ff;outline-offset:3px}");         //  Show an outline for keyboard users.
        html.append(".nav-actions form{margin:0}.nav-actions button{font:inherit;cursor:pointer}");
        html.append("@media(max-width:760px){.grid{grid-template-columns:1fr 1fr}.priority{grid-template-columns:1fr 1fr}}");     //  On small screens, use 2 columns instead of 4.

        html.append(".release{display:inline-block;margin:0 0 10px;padding:4px 10px;border-radius:999px;font-size:13px;font-weight:700;letter-spacing:.04em}");
        html.append(".release-prod{background:#14432a;color:#9be7b6}.release-staging{background:#4a3a12;color:#ffd98a}.release-local{background:#2a3442;color:#b8c4d2}");
        html.append("</style>");                                                                    //  CSS ends here.
        html.append("</head><body><main>");                                                         //  The visible part of the page starts.
    }





    //  ------------------------------------------------------------------------
    //  addHeader(html)
    //
    //  WHAT IT DOES:
    //      Writes the page title, a short description, and the row of navigation buttons (Add Lead, View Logs, Sign out, Activity Lab).
    //  ------------------------------------------------------------------------
    private static void addHeader(StringBuilder html) {
        html.append("<h1>SSCRM &mdash; Today</h1>");        //  &mdash; is HTML code for a long dash: —

        //  Final Project: a small badge showing WHERE this runs and WHICH build it is,
        //  so staging and production can't be confused on screen.  (The class name colors it: prod, staging, or local.)
        String environment = HealthPage.ENVIRONMENT;
        String badgeColor = environment.equals("prod") ? "release-prod" : environment.equals("staging") ? "release-staging" : "release-local";
        html.append("<p class=\"release ").append(badgeColor).append("\">")
            .append(HttpUtil.escape(environment.toUpperCase())).append(" &middot; build ")
            .append(HttpUtil.escape(HealthPage.VERSION)).append("</p>");
        html.append("<p class=\"muted\">A quick CRM view of the customers, opportunities, and follow-ups that need action.</p>");
        //  These are links styled as buttons because they navigate to other pages.
        html.append("<nav class=\"nav-actions\" aria-label=\"CRM actions\">");      //  aria-label helps screen readers know what this group is.
        html.append("<a class=\"nav-button nav-primary\" href=\"/add-lead\">Add Lead</a>");
        html.append("<a class=\"nav-button nav-secondary\" href=\"/logs\">View Logs</a>");
        html.append("<form action=\"/logout\" method=\"post\"><button class=\"nav-button nav-secondary\" type=\"submit\">Sign out</button></form>");     //  Sign out is a POST form (not a link) so a random link can't sign you out.
        html.append("<a class=\"nav-button nav-secondary\" href=\"/activity-lab\">Activity Lab</a>");
        html.append("</nav>");
    }





    //  ------------------------------------------------------------------------
    //  addMetrics(html, metrics, money)
    //
    //  WHAT IT DOES:
    //      Writes the four "number cards" at the top of the dashboard:
    //      Active Opportunities, Pipeline Value, Weighted Pipeline, Average Deal.
    //
    //  GETS:    the builder, the scoreboard snapshot, and the $ formatter.
    //  ------------------------------------------------------------------------
    private static void addMetrics(StringBuilder html, BusinessMetrics metrics, NumberFormat money) {
        html.append("<section class=\"panel\">");
        html.append("<h2>Customer &amp; Revenue Intelligence</h2>");        //  &amp; is HTML code for the "&" symbol.
        html.append("<div class=\"grid\">");

        html.append(metricCard("Active Opportunities", String.valueOf(metrics.getActiveOpportunities())));     //  String.valueOf turns the number 5 into the text "5".
        html.append(metricCard("Pipeline Value", money.format(metrics.getTotalPipelineValue())));             //  money.format turns 1234.5 into "$1,234.50".
        html.append(metricCard("Weighted Pipeline", money.format(metrics.getWeightedPipelineValue())));
        html.append(metricCard("Average Active Deal", money.format(metrics.getAverageActiveDealValue())));
        html.append("</div></section>");
    }





    //  ------------------------------------------------------------------------
    //  addPipelineHealth(html, status)
    //
    //  WHAT IT DOES:
    //      Writes the "Pipeline Health" box and colors the word like a traffic light:
    //         green = Healthy,   yellow = Needs Attention,   red = At Risk.
    //
    //  GETS:           the builder, and the health word from CRMService.
    //  ------------------------------------------------------------------------
    private static void addPipelineHealth(StringBuilder html, String status) {
        String color = "#54d9a0";                                   //  Start with GREEN, and change it only if needed.
        if (status.equals("Needs Attention")) color = "#ffd166";    //  YELLOW.
        if (status.equals("At Risk")) color = "#ff7b83";            //  RED.

        //  A text block (""" ... """) lets us write the HTML the way it looks, without \" everywhere.
        //  The \ at the end of a line means "don't add a line break here," so the page comes out on one line, same as before.
        //  .formatted(...) fills in each %s, in order:  1st %s = the color,  2nd %s = the health word.
        html.append("""
                <section class="panel" style="margin-top:16px">\
                <h2>Pipeline Health</h2>\
                <p style="font-size:1.5rem;font-weight:bold;color:%s">%s</p>\
                <p class="muted">Based on active opportunities and follow-up dates.</p>\
                </section>""".formatted(color, HttpUtil.escape(status)));      //  escape(...) makes text safe to put in a web page (see HttpUtil.java).
    }





    //  ------------------------------------------------------------------------
    //  addNeedsAction(html, actions, money)
    //
    //  WHAT IT DOES:
    //      Writes the "Needs Action" box: a heading row, and then one row for each of the top to-do items.
    //
    //  GETS:           the builder, the to-do list, and the $ formatter.
    //  ------------------------------------------------------------------------
    private static void addNeedsAction(StringBuilder html, List<CRMService.ActionItem> actions, NumberFormat money) {
        html.append("<section class=\"panel\" style=\"margin-top:16px\">");
        html.append("<h2>Needs Action</h2>");
        html.append("<p class=\"muted\">These customers need more than attention.  They need a sales action.</p>");
        html.append("<div class=\"priority muted\"><div>Customer</div><div>Stage / Value</div><div>Action</div><div>Score</div></div>");      //  The column titles.

        for (CRMService.ActionItem item : actions) addActionRow(html, item, money);        //  One row per to-do item.

        html.append("</section>");
    }





    //  ------------------------------------------------------------------------
    //  addActionRow(html, item, money)
    //
    //  WHAT IT DOES:
    //      Writes ONE row of the "Needs Action" list:
    //         [ name + company ] [ stage + value ] [ action ] [ score ]
    //  ------------------------------------------------------------------------
    private static void addActionRow(StringBuilder html, CRMService.ActionItem item, NumberFormat money) {
        Lead lead = item.getLead();     //  Pull the customer out of the row box.

        //  The row's 4 columns, top to bottom:
        //      Column 1: name (bold) with company under it.
        //      Column 2: stage with $ under it.
        //      Column 3: what to do.
        //      Column 4: priority points.
        html.append("""
                <div class="priority">\
                <div><strong>%s</strong><br><span class="muted">%s</span></div>\
                <div>%s<br><span class="muted">%s</span></div>\
                <div class="action">%s</div>\
                <div class="score">%s</div>\
                </div>""".formatted(
                HttpUtil.escape(lead.getName()), HttpUtil.escape(lead.getCompany()),
                HttpUtil.escape(lead.getStatus()), money.format(lead.getEstimatedValue()),
                HttpUtil.escape(item.getAction()),
                item.getScore()));
    }





    //  ------------------------------------------------------------------------
    //  addSalesFunnel(html, service, money)
    //
    //  WHAT IT DOES:
    //      Writes the big "Sales Funnel" table that lists EVERY lead (open and closed).
    //      First the column titles, then one row per lead.
    //  ------------------------------------------------------------------------
    private static void addSalesFunnel(StringBuilder html, CRMService service, NumberFormat money) {
        html.append("<h2 style=\"margin-top:24px\">Sales Funnel</h2>");
        html.append("<table><thead><tr>");      //  <thead> = the title row of the table.
        html.append("<th>ID</th><th>Contact</th><th>Company</th><th>Stage</th>");
        html.append("<th>Est. Value</th><th>Probability</th><th>Weighted</th><th>Next Follow-Up</th>");
        html.append("</tr></thead><tbody>");    //  <tbody> = where the data rows go.

        for (Lead lead : service.getLeads()) addLeadRow(html, lead, money);        //  One table row per lead.

        html.append("</tbody></table>");
    }





    //  ------------------------------------------------------------------------
    //  addLeadRow(html, lead, money)
    //
    //  WHAT IT DOES:
    //      Writes ONE row of the Sales Funnel table.  The "Stage" column is a dropdown menu with the lead's current stage already picked.
    //
    //  NOTE: The dropdown is only for looks right now.  Changing it in the browser does NOT save anything back to the CRM.
    //  ------------------------------------------------------------------------
    private static void addLeadRow(StringBuilder html, Lead lead, NumberFormat money) {
        //  <tr> = start a table row.   <td> = one cell in the row.
        //  First 3 cells: ID, contact, company.  Then we start the dropdown menu.
        html.append("""
                <tr><td>%s</td><td>%s</td><td>%s</td><td><select>""".formatted(
                lead.getId(), HttpUtil.escape(lead.getName()), HttpUtil.escape(lead.getCompany())));

        for (String stage : PIPELINE_STAGES) {                          //  Add one menu choice for every stage.
            String selected = "";
            if (stage.equalsIgnoreCase(lead.getStatus())) selected = " selected";      //  If this is the lead's stage, mark it as the picked one.
            html.append("<option").append(selected).append('>').append(HttpUtil.escape(stage)).append("</option>");
            //  ^ Plain append here, not .formatted(): this line runs 7 times for EVERY lead, and .formatted() is slower.
        }

        String probability = String.format(Locale.US, "%.0f%%", lead.getProbability() * 100);     //  0.8 x 100 = 80, shown as "80%".  (%.0f = no decimals, %% = a real % sign.)
        String followUp = lead.getNextFollowUp() == null
                ? "&mdash;"                                             //  No date?  Show a dash instead of the word "null."
                : lead.getNextFollowUp().toString();                    //  Has a date?  Show it (like 2026-10-26).

        //  Close the dropdown, then the last 4 cells: value, probability, weighted value, follow-up.  Then end the row.
        html.append("""
                </select></td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>""".formatted(
                money.format(lead.getEstimatedValue()), probability, money.format(lead.getWeightedValue()), followUp));
    }





    //  ------------------------------------------------------------------------
    //  addPageEnd(html)
    //
    //  WHAT IT DOES:   Closes the HTML tags we opened in addPageStart().
    //                  Every opening tag needs a matching closing tag.
    //  ------------------------------------------------------------------------
    private static void addPageEnd(StringBuilder html) {
        html.append("</main></body></html>");
    }





    //  ------------------------------------------------------------------------
    //  metricCard(label, value)
    //
    //  WHAT IT DOES:
    //      Makes the HTML for ONE small number card, like:
    //          Pipeline Value
    //          $297,650.00
    //
    //  GETS:           the label (small gray text) and the value (big bold text).
    //  GIVES BACK:     the card's HTML as a String.
    //  ------------------------------------------------------------------------
    private static String metricCard(String label, String value) {
        return """
                <div class="card"><div class="muted">%s</div><div class="value">%s</div></div>""".formatted(
                HttpUtil.escape(label), HttpUtil.escape(value));
    }
}
