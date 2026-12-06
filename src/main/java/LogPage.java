//  ============================================================================
//  FILE: LogPage.java
//
//  OVERVIEW:
//      The program keeps a diary called "sscrm.log."  Every time something
//      happens (a login, a new lead, an error), a line gets written in it.
//
//      This page opens that diary and shows it as a nice table in the
//      browser.  It also includes a little bit of JavaScript so you can:
//          - filter by type (INFO, WARNING, SEVERE, FINE)
//          - search for words
//          - click a column title to sort by that column
//
//      So it's two languages working together:
//          JAVA       (on the server) reads the file and builds the table.
//          JAVASCRIPT (in the browser) sorts and filters it after it arrives.
//  ============================================================================

import com.sun.net.httpserver.HttpExchange;     //  One request from the browser + our reply.
import com.sun.net.httpserver.HttpHandler;      //  Anything that can answer a web request.

import java.io.IOException;                     //  The error for reading/writing problems.
import java.io.OutputStream;                    //  The pipe we write the reply into.
import java.nio.charset.StandardCharsets;       //  UTF-8 and friends.
import java.nio.file.Files;                     //  Tools for reading files.
import java.nio.file.Path;                      //  A file's location.
import java.util.regex.Matcher;                 //  Checks ONE line against a pattern and pulls out the pieces.
import java.util.regex.Pattern;                 //  A "pattern" (regex) that describes what a line should look like.


public class LogPage implements HttpHandler {

    //  ------------------------------------------------------------------------
    //  LOG_ENTRY: the "shape" a log line must have.
    //
    //  A regex (regular expression) is like a cookie cutter for text.
    //  This one matches lines like:
    //
    //      2026-10-26 14:05:09 [INFO] [Main] SSCRM logging configuration loaded
    //      \_____ group 1 ___/  \_2_/ \_3_/  \_____________ group 4 _________/
    //
    //  Pieces of the pattern:
    //      ^                   = start of the line
    //      \\d{4}              = exactly 4 digits (the year)
    //      ( ... )             = a "group": a piece we want to pull out
    //      \\[([^]]+)\\]       = a [ then "anything that isn't ]" then a ]
    //      (.*)                = everything else (the message)
    //      $                   = end of the line
    //  ------------------------------------------------------------------------
    private static final Pattern LOG_ENTRY = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}) \\[([^]]+)\\] \\[([^]]+)\\] (.*)$");





    //  ------------------------------------------------------------------------
    //  handle(exchange)
    //
    //  WHAT IT DOES:
    //      Builds and sends the log page, in 4 steps:
    //          1) Make sure the visitor is on this computer.
    //          2) Write the top of the page (styles, filters, table headings).
    //          3) Read sscrm.log and add one table row per valid line.
    //          4) Write the JavaScript (sorting/filtering) and send the page.
    //
    //  GETS: the exchange (request + reply).
    //  ------------------------------------------------------------------------
    @Override
    public void handle(HttpExchange exchange) throws IOException {

        //  Only a browser on this computer can open the log viewer, because it may contain application details.
        if (!HttpUtil.isLocalRequest(exchange)) {      //  Only allow visitors from THIS computer.  (The rule lives in HttpUtil.java.)
            exchange.sendResponseHeaders(403, -1);      //  403 = Forbidden.
            exchange.close();
            return;
        }


        //  STEP 2: The top of the page.  The table's <tbody> is left OPEN at
        //  the end, so we can pour the log rows into it next.

        StringBuilder html = new StringBuilder("""
                <!DOCTYPE html>
                <html lang="en">
                <head>
                <meta charset="UTF-8">
                <title>SSCRM Logs</title>
                
                <style>
                    body { background:#101820; color:#eee; font:14px Arial; padding:28px; }
                    a { color:#8fc8ff; }
                    select, input, button { padding:9px; margin:8px 8px 16px 0; }
                    table { width:100%; border-collapse:collapse; }
                    th, td { padding:11px; border:1px solid #374151; text-align:left; }
                    th { background:#233247; }
                    tr:nth-child(even) { background:#192633; }
                    tr[hidden] { display:none; }
                    .sort-heading { background:none; border:0; color:inherit; font:inherit;
                                    font-weight:bold; padding:0; margin:0; width:100%;
                                    text-align:left; cursor:pointer; }
                    .sort-heading:hover { color:#a9d6ff; }
                    .sort-heading:focus-visible { outline:2px solid #8fc8ff; outline-offset:3px; }
                    .sort-arrow { float:right; color:#b6c7d8; }
                </style>
                
                </head>
                
                <body>

                <h1>SSCRM — Application Logs</h1>
                <p><a href="/">Back to Dashboard</a></p>

                <select id="level">
                    <option value="ALL">All levels</option>
                    <option>INFO</option>
                    <option>FINE</option>
                    <option>WARNING</option>
                    <option>SEVERE</option>
                </select>

                <input id="search" placeholder="Search logs...">

                <table>
                <thead>
                <tr>
                    <th>No.</th>
                    <th><button type="button" class="sort-heading" data-column="1">Timestamp <span class="sort-arrow">▼</span></button></th>
                    <th><button type="button" class="sort-heading" data-column="2">Type <span class="sort-arrow">↕</span></button></th>
                    <th><button type="button" class="sort-heading" data-column="3">Source <span class="sort-arrow">↕</span></button></th>
                    <th><button type="button" class="sort-heading" data-column="4">Details <span class="sort-arrow">↕</span></button></th>
                </tr>
                </thead>
                <tbody id="entries">
                """);


        //  ^ The column titles are <button>s so you can click them (and use them with a keyboard).
        //  data-column="1" tells the JavaScript which column each button sorts.

        //  Read the log file one line at a time and make a new table row for each message that we can understand.

        Path file = Path.of("sscrm.log");       //  The log file, in the folder where the program was started.

        if (Files.exists(file)) {               //  No file yet?  Then just show an empty table.
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {      //  Read EVERY line of the file into a list, then loop through it.

                Matcher match = LOG_ENTRY.matcher(line);        //  Hold the line up to the cookie cutter.

                if (!match.matches()) continue;                 //  Wrong shape (like a Java error's extra lines)?  Skip it.

                html.append("<tr><td></td><td>").append(HttpUtil.escape(match.group(1)))       //  Empty first cell = the "No." column.  JavaScript fills in the numbers later.
                        .append("</td><td>").append(HttpUtil.escape(match.group(2)))             //  Group 2 = the level (INFO, WARNING...).
                        .append("</td><td>").append(HttpUtil.escape(match.group(3)))             //  Group 3 = the source (which class wrote it).
                        .append("</td><td>").append(HttpUtil.escape(match.group(4)))             //  Group 4 = the message.
                        .append("</td></tr>");
                //  ^ Every piece is escaped, because log messages can contain text that a user typed (like a lead's name).
            }
        }

        //  STEP 4: Close the table and add the JavaScript. (Everything inside this text block runs in the BROWSER, not in Java.)

        html.append("""
                </tbody></table>

                <script>
                    const level = document.getElementById('level');
                    const search = document.getElementById('search');
                    const body = document.getElementById('entries');

                    function filterRows() {
                        for (const row of body.rows) {
                            const levelMatch = level.value === 'ALL'
                                || row.cells[2].textContent === level.value;

                            const textMatch = row.textContent.toLowerCase()
                                .includes(search.value.toLowerCase());

                            row.hidden = !(levelMatch && textMatch);
                        }

                        numberRows();
                    }

                    level.addEventListener('change', filterRows);
                    search.addEventListener('input', filterRows);

                    //  The table starts with newest log entries first.
                    let sortColumn = 1;
                    let ascending = false;
                    const sortButtons = document.querySelectorAll('.sort-heading');

                    function sortRows() {
                        [...body.rows].sort((a, b) => {
                            const first = a.cells[sortColumn].textContent.trim();
                            const second = b.cells[sortColumn].textContent.trim();
                            const comparison = first.localeCompare(second, undefined,
                                    { numeric:true, sensitivity:'base' });

                            return ascending ? comparison : -comparison;
                        }).forEach(row => body.appendChild(row));

                        //  One arrow for the sorted column, two for the others.
                        for (const button of sortButtons) {
                            const isActive = Number(button.dataset.column) === sortColumn;
                            const arrow = button.querySelector('.sort-arrow');
                            arrow.textContent = !isActive ? '↕' : (ascending ? '▲' : '▼');
                            button.closest('th').setAttribute('aria-sort',
                                    !isActive ? 'none' : (ascending ? 'ascending' : 'descending'));
                        }

                        numberRows();
                    }

                    for (const button of sortButtons) {
                        button.addEventListener('click', () => {
                            const clickedColumn = Number(button.dataset.column);

                            if (clickedColumn === sortColumn) ascending = !ascending;
                            else {
                                sortColumn = clickedColumn;
                                ascending = true;
                            }

                            sortRows();
                        });
                    }

                    function numberRows() {
                        let number = 1;

                        for (const row of body.rows) {
                            row.cells[0].textContent = row.hidden ? '' : number++;
                        }
                    }

                    sortRows();

                </script>
                </body>
                </html>
                """);

        //  ^ WHAT THE JAVASCRIPT ABOVE DOES (comments can't go inside the
        //    text block without ending up on the web page, so they're here):
        //
        //    filterRows()
        //        Checks every row.  A row stays visible only if BOTH:
        //          - its Type matches the dropdown (or the dropdown says "All"), AND
        //          - its text contains whatever is typed in the search box.
        //        Runs every time the dropdown changes or a key is typed.
        //
        //    sortRows()
        //        Sorts the rows by the chosen column, then puts them back in
        //        the table in that order.  "numeric:true" makes "10" come
        //        after "9" (instead of after "1").  Then it updates the arrows:
        //        ▲ = going up, ▼ = going down, ↕ = this column isn't sorted.
        //
        //    The click handler on each heading
        //        Click the SAME column again  -> flip the direction.
        //        Click a DIFFERENT column     -> sort by it, going up.
        //
        //    numberRows()
        //        Fills the "No." column with 1, 2, 3... for visible rows only.
        //        Hidden rows get a blank number.
        //
        //    sortRows() at the very end
        //        Runs once when the page loads, so newest entries show first.



        byte[] response = html.toString().getBytes(StandardCharsets.UTF_8);       //  Text -> bytes.

        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");   //  "This is a web page."
        exchange.getResponseHeaders().set("Cache-Control", "no-store");  //  Always fetch fresh logs, never an old saved copy.
        exchange.sendResponseHeaders(200, response.length);        //  200 = OK.  Plus how many bytes are coming.

        try (OutputStream output = exchange.getResponseBody()) {   //  Auto-closes the pipe when done.
            output.write(response);
        }
    }
}
