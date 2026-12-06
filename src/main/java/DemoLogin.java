//  ============================================================================
//  FILE: DemoLogin.java
//
//  OVERVIEW:
//      This is the program's bouncer.  It handles signing in and signing out.
//
//      HOW SIGNING IN WORKS (like a wristband at a concert):
//          1) You type the username and password.
//          2) If they're right, we make a long random code (the "token")
//             and write it down in our list, with an expiration time.
//          3) We give the browser that code inside a "cookie" (the wristband).
//          4) Every time the browser visits a page, it shows the cookie.
//             We check our list: "Is this wristband real, and not expired?"
//
//      Signing out = we tear up the wristband (remove it from our list) and
//      tell the browser to throw its cookie away.
//
//      WARNING: The username and password are written right in the code.
//  A real application should never store a password like this; this login is only for the school demonstration.
//  ============================================================================

import com.sun.net.httpserver.HttpExchange;     //  One request from the browser + our reply.
import com.sun.net.httpserver.HttpHandler;      //  Anything that can answer a web request.

import java.io.IOException;                     //  The error for reading/writing problems.
import java.io.OutputStream;                    //  The pipe we write the reply into.
import java.nio.charset.StandardCharsets;       //  UTF-8 and friends.
import java.security.MessageDigest;             //  Used here for its "safe compare" tool.
import java.security.SecureRandom;              //  Random numbers that are hard to guess (good for secrets).
import java.time.Instant;                       //  An exact moment in time.
import java.util.Base64;                        //  Turns raw bytes into normal letters and numbers.
import java.util.Map;                           //  A "dictionary" type.
import java.util.concurrent.ConcurrentHashMap;  //  A dictionary that's safe if many requests use it at once.
import java.util.logging.Logger;                //  The diary writer.


//  Temporary local sign-in for Assignment 7. This is NOT production authentication.
public class DemoLogin implements HttpHandler {

    private static final Logger logger = Logger.getLogger(DemoLogin.class.getName());      //  This page's diary writer.
    private static final SecureRandom random = new SecureRandom();     //  The "dice" for making wristband codes.  Hard to predict.
    private static final String USERNAME = "demo";                     //  The one allowed username.
    private static final String PASSWORD = "Abracadabra";              //  The one allowed password.  (Demo only!)
    private static final String SESSION_COOKIE = "sscrm_session=";     //  The cookie's name, with "=" already attached.
    private static final long SESSION_SECONDS = 1800;                  //  1800 seconds = 30 minutes until the wristband expires.

    private final Map<String, Instant> sessions = new ConcurrentHashMap<>();       //  The guest list:  wristband code -> when it expires.





    //  ------------------------------------------------------------------------
    //  isSignedIn(exchange)
    //
    //  WHAT IT DOES:
    //      Answers: "Is this visitor wearing a real, unexpired wristband?"
    //
    //  HOW:
    //      1) Read the browser's cookies.  None?  Not signed in.
    //      2) Cookies come as one line like  "a=1; sscrm_session=XYZ; b=2". Split on ";" and look for the one starting with "sscrm_session=".
    //      3) Cut off the name to get just the code ("XYZ").
    //      4) Look up that code on our guest list.
    //             Not there?  Not signed in.
    //             There?  Signed in ONLY if "now" is before the expiration time.
    //
    //  GIVES BACK:  true = signed in,  false = not signed in.
    //  ------------------------------------------------------------------------

    public boolean isSignedIn(HttpExchange exchange) {
        String cookie = exchange.getRequestHeaders().getFirst("Cookie");       //  Get the browser's cookie line.
        if (cookie == null) return false;                                       //  No cookies at all = no wristband.

        for (String part : cookie.split(";")) {                                 //  Look at each cookie one at a time.
            String value = part.trim();
            if (!value.startsWith(SESSION_COOKIE)) continue;                    //  Not our cookie?  Skip it.

            Instant expires = sessions.get(value.substring(SESSION_COOKIE.length()));     //  substring(...) chops off "sscrm_session=" so only the code is left.
            if (expires == null) return false;                                  //  Code isn't on the guest list (fake or old).
            return Instant.now().isBefore(expires);                             //  Real code.  Is it still before the expiration time?
        }
        return false;                                                           //  Looked at every cookie, none were ours.
    }





    //  ------------------------------------------------------------------------
    //  handle(exchange)
    //
    //  WHAT IT DOES:
    //      Answers requests for BOTH /login and /logout.
    //
    //      /logout  (POST only)
    //          -> remove the wristband from our list, tell the browser to delete its cookie, and send them back to /login.
    //
    //      /login  GET
    //          -> already signed in?  Go to the dashboard.
    //          -> otherwise, show the login form.
    //
    //      /login  POST  (the form was submitted)
    //          -> read the username and password
    //          -> wrong?  Show the form again with an error.
    //          -> right?  Make a new wristband, give it to the browser, and send them to the dashboard.
    //  ------------------------------------------------------------------------

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!HttpUtil.isLocalRequest(exchange)) {      //  Only allow visitors from THIS computer.  (The rule lives in HttpUtil.java.)
            exchange.sendResponseHeaders(403, -1);      //  403 = Forbidden.
            exchange.close();
            return;
        }

        String path = exchange.getRequestURI().getPath();       //  Which address?  "/login" or "/logout"
        String method = exchange.getRequestMethod();            //  "GET" or "POST"

        //  ======== SIGN OUT ========
        if (path.equals("/logout")) {
            if (!method.equals("POST")) {       //  Sign-out must be POST, so a sneaky link on another site can't sign you out.
                exchange.getResponseHeaders().set("Allow", "POST");
                send(exchange, 405, "Sign out using the Sign out button.");
                return;
            }

            String cookie = exchange.getRequestHeaders().getFirst("Cookie");
            if (cookie != null) {
                for (String part : cookie.split(";")) {
                    String value = part.trim();
                    if (value.startsWith(SESSION_COOKIE)) {
                        sessions.remove(value.substring(SESSION_COOKIE.length()));     //  Tear up the wristband: remove the code from the guest list.
                    }
                }
            }

            exchange.getResponseHeaders().add("Set-Cookie",
                    "sscrm_session=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict");      //  Max-Age=0 = "browser, delete this cookie right now."
            logger.info("Demo user signed out");
            redirect(exchange, "/login");       //  Send them back to the login page.
            return;
        }






        //  ======== LOGIN ========

        if (!path.equals("/login")) {           //  Any other address isn't ours.
            send(exchange, 404, "Page not found");
            return;
        }

        if (method.equals("GET")) {             //  GET = "show me the login page."
            if (isSignedIn(exchange)) {         //  Already wearing a wristband?
                redirect(exchange, "/");        //  Skip the form, go straight to the dashboard.
                return;
            }
            logger.info("Login page displayed");
            send(exchange, 200, loginForm(""));     //  "" = no error message.
            return;
        }

        if (!method.equals("POST")) {           //  Only GET and POST are allowed here.
            exchange.getResponseHeaders().set("Allow", "GET, POST");
            send(exchange, 405, "Method not allowed");
            return;
        }


        //  ---- It's a POST: the user clicked "Sign in." ----
        byte[] body = exchange.getRequestBody().readNBytes(1025);      //  Read at most 1025 bytes (1 more than the limit, to detect "too big").
        if (body.length > 1024) {                                       //  1 KB is plenty for a username and password.
            logger.warning("Login rejected: form too large");
            send(exchange, 413, loginForm("Login request is too large."));
            return;
        }

        String username;
        String password;

        try {
            Map<String, String> fields = HttpUtil.parseForm(new String(body, StandardCharsets.UTF_8));     //  "username=demo&password=..." -> {username: demo, password: ...}
            username = fields.getOrDefault("username", "");         //  Missing?  Use "" so we never get null.
            password = fields.getOrDefault("password", "");
        }
        catch (IllegalArgumentException ex) {             //  Garbled form data (like a broken "%" code).
            logger.warning("Malformed login form rejected");
            send(exchange, 400, loginForm("Invalid login form."));
            return;
        }



        //  MessageDigest.isEqual compares the two passwords in a "constant time" way.
        //  A normal compare can stop early at the first wrong letter, and a hacker could time how long it takes to guess letters one by one.
        //  This one always takes the same time, so there's nothing to measure.

        boolean passwordMatches = MessageDigest.isEqual(
                password.getBytes(StandardCharsets.UTF_8), PASSWORD.getBytes(StandardCharsets.UTF_8));


        if (!username.equals(USERNAME) || !passwordMatches) {      //  Wrong username OR wrong password.
            //  We can write that a login worked or failed, but we must never put somebody's password into the log file.
            logger.warning("Login rejected: invalid credentials");
            send(exchange, 401, loginForm("Incorrect username or password."));     //  Same message either way, so a hacker can't tell WHICH one was wrong.
            return;
        }



        //  ---- Correct!  Make a wristband. ----

        byte[] sessionBytes = new byte[24];             //  24 empty bytes...
        random.nextBytes(sessionBytes);                 //  ...filled with secure random values.
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(sessionBytes);       //  Turn them into safe letters/numbers for a cookie.
        sessions.put(token, Instant.now().plusSeconds(SESSION_SECONDS));                            //  Add to the guest list: expires 30 minutes from now.


        exchange.getResponseHeaders().add("Set-Cookie",
                SESSION_COOKIE + token + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + SESSION_SECONDS);
        //  ^ Give the browser its wristband.
        //    Path=/           -> send it for every page on this site.
        //    HttpOnly         -> JavaScript can't read it (harder to steal).
        //    SameSite=Strict  -> other websites can't make the browser send it.
        //    Max-Age=1800     -> the browser forgets it after 30 minutes.
        logger.info("Demo user signed in successfully");
        redirect(exchange, "/");        //  Welcome in!  Off to the dashboard.
    }





    //  ------------------------------------------------------------------------
    //  loginForm(error)
    //
    //  WHAT IT DOES:
    //      Builds the HTML for the login form (just the inside part; send()  wraps it in the full page).
    //      If there's an error message, it adds a red box with that message above the form.
    //
    //  GETS: the error text ("" means no error).
    //  GIVES BACK: the form's HTML as a String.
    //
    //  NOTE: The error is NOT escaped, but that's OK here because every error message is written by us in the code, never typed by a user.
    //  ------------------------------------------------------------------------

    private static String loginForm(String error) {
        String feedback = error.isEmpty() ? "" : "<p class='error' role='alert'>" + error + "</p>";        //  No error?  Nothing.  Error?  A red alert box.
        return """
                <p class='muted'>Sign in to open the CRM dashboard.</p>
                """ + feedback + """
                <form method='post' action='/login'>
                    <label>Username
                        <input name='username' autocomplete='username' value='demo' required>
                    </label>

                    <label>Password
                        <input name='password' type='password' autocomplete='current-password' required autofocus>
                    </label>
                    <button type='submit'>Sign in to SSCRM</button>
                </form>
                <p class='muted small'>Local classroom demonstration only. Pwd value='Abracadabra'. No database or real user accounts.</p>
                """;
        //  ^ Text block + feedback + text block, glued together with "+".
        //    type='password' makes the browser show dots instead of letters.
    }





    //  ------------------------------------------------------------------------
    //  redirect(exchange, destination)
    //
    //  WHAT IT DOES:
    //      Tells the browser "go to this other address instead." The browser then automatically loads that address.
    //
    //  GETS:           where to send them (like "/login" or "/").
    //  ------------------------------------------------------------------------
    private static void redirect(HttpExchange exchange, String destination) throws IOException {
        exchange.getResponseHeaders().set("Location", destination);         //  "Go here."
        exchange.getResponseHeaders().set("Cache-Control", "no-store");     //  "Don't remember this answer."
        exchange.sendResponseHeaders(303, -1);                              //  303 = "See Other" (redirect).  -1 = no body.
        exchange.close();
    }





    //  ------------------------------------------------------------------------
    //  send(exchange, status, content)
    //
    //  WHAT IT DOES:
    //      Wraps the given content in the full login-page design (styles, title, centered box) and sends it to the browser.
    //
    //  GETS:  the HTTP status code, and the HTML to put inside the box.
    //  ------------------------------------------------------------------------
    private static void send(HttpExchange exchange, int status, String content) throws IOException {
        String html = """
                <!DOCTYPE html><html lang='en'><head><meta charset='utf-8'>
                <meta name='viewport' content='width=device-width, initial-scale=1'>
                <title>SSCRM — Sign in</title>
                <style>
                *{box-sizing:border-box}
                body{min-height:100vh;display:grid;place-items:center;margin:0;padding:24px;
                background:#10151d;color:#e9eef5;font:16px Arial,sans-serif}

                main{width:100%;max-width:430px;background:#18212c;border:1px solid #354557;
                padding:30px;border-radius:14px}
                h1{margin:0 0 8px;font-size:27px}
                label{display:block;margin:18px 0 8px;font-weight:600}
                input{display:block;width:100%;padding:12px;margin-top:8px;border-radius:7px;
                background:#0e1722;color:#fff;border:1px solid #5b7189;font:inherit}
                button{background:#3385e5;color:white;border:0;border-radius:7px;
                padding:13px 18px;margin-top:14px;width:100%;font:inherit;font-weight:700;cursor:pointer}
                .muted{color:#aab8c6}.small{font-size:13px;margin-top:22px}
                .error{background:#4a2228;color:#ffd7dc;padding:10px;border-radius:5px}
                </style>
                </head><body><main><h1>SSCRM — Login</h1>
                """ + content + "</main></body></html>";
        //  ^ "place-items:center" in the CSS is what puts the login box in the middle of the screen.

        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);  //  Text -> bytes.

        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);


        try (OutputStream output = exchange.getResponseBody()) {     //  Auto-closes the pipe when done.
            output.write(bytes);
        }
    }
}
