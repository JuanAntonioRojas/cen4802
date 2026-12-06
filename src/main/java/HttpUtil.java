//  ============================================================================
//  FILE: HttpUtil.java
//
//  OVERVIEW:
//      A small toolbox of helpers that more than one page needs.
//      Before this file existed, the same form-reading loop was copied into
//      LeadForm, DemoLogin, and ActivityLab, and the same escape() method was
//      copied into four pages.  Now each one lives here ONE time, so a fix
//      only has to be made in one place.  (Programmers call this "DRY":
//      Don't Repeat Yourself.)
//
//      Everything here is "static," so you call it on the class itself:
//          HttpUtil.parseForm(body)        HttpUtil.escape(text)
//  ============================================================================

import com.sun.net.httpserver.HttpExchange;     //  One request from the browser + our reply.

import java.net.InetAddress;                    //  An IP address, like 127.0.0.1 or 172.17.0.1.
import java.net.URLDecoder;                     //  Turns "James+Smith" back into "James Smith", "%21" into "!", etc.
import java.nio.charset.StandardCharsets;       //  UTF-8 and friends.
import java.util.HashMap;                       //  A "dictionary": look up a value by its key.
import java.util.Map;                           //  The general "dictionary" type.


public final class HttpUtil {

    //  "private" constructor = nobody can do "new HttpUtil()".  It's a toolbox, not an object.
    private HttpUtil() { }


    //  Read ONCE when the program starts.  Normally false, so only this computer can visit.
    //  The Docker container sets SSCRM_TRUST_PRIVATE_NETWORK=true (see infra/main.tf), because inside
    //  a container the browser's requests arrive from Docker's private network, not from 127.0.0.1.
    private static final boolean TRUST_PRIVATE_NETWORK =
            "true".equalsIgnoreCase(System.getenv("SSCRM_TRUST_PRIVATE_NETWORK"));





    //  ------------------------------------------------------------------------
    //  isLocalRequest(exchange)
    //
    //  WHAT IT DOES:
    //      The pages call this before doing anything.  It answers: "Is this visitor allowed in?"
    //      Before this method existed, four pages each checked isLoopbackAddress() on their own.
    //
    //  GIVES BACK:     true = let them in,  false = send 403 Forbidden.
    //  ------------------------------------------------------------------------
    public static boolean isLocalRequest(HttpExchange exchange) {
        return isAllowedAddress(exchange.getRemoteAddress().getAddress(), TRUST_PRIVATE_NETWORK);
    }





    //  ------------------------------------------------------------------------
    //  isAllowedAddress(address, trustPrivateNetwork)
    //
    //  WHAT IT DOES:
    //      The actual rule, kept separate so a unit test can check it without a real web request.
    //          - 127.0.0.1 (this computer) is ALWAYS allowed.
    //          - Private addresses (10.x, 172.16-31.x, 192.168.x) are allowed ONLY when trustPrivateNetwork is true.
    //          - Everything else (the public internet) is never allowed.
    //
    //  WHY IS THIS STILL SAFE IN DOCKER?
    //      Terraform publishes the container's port on 127.0.0.1 only, so other computers can't reach it at all.
    //  ------------------------------------------------------------------------
    static boolean isAllowedAddress(InetAddress address, boolean trustPrivateNetwork) {
        if (address.isLoopbackAddress()) return true;                       //  This same computer.
        return trustPrivateNetwork && address.isSiteLocalAddress();         //  "Site-local" = Java's name for a private address.
    }





    //  ------------------------------------------------------------------------
    //  parseForm(body)
    //
    //  WHAT IT DOES:
    //      Browsers send form data as one long line, like:  name=James+Smith&company=Apex&value=500
    //      This method chops it up into a dictionary:
    //          name    -> James Smith
    //          company -> Apex
    //          value   -> 500
    //
    //  HOW:
    //      1) Split on "&" to get each "key=value" pair.
    //      2) Split each pair on the FIRST "=" into key and value.
    //      3) Decode them (turn "+" back into spaces, "%24" back into "$", etc.).
    //
    //  GETS:           the raw form text.
    //  GIVES BACK:     the dictionary (Map) of field names to values.
    //  CAREFUL:        URLDecoder throws an IllegalArgumentException if the text is garbled (like a broken "%" code).
    //                  We let that error go back to whoever called us, so each page can answer with its own 400 message.
    //  ------------------------------------------------------------------------
    public static Map<String, String> parseForm(String body) {
        Map<String, String> fields = new HashMap<>();       //  An empty dictionary.

        for (String pair : body.split("&")) {               //  "name=James&company=Apex" -> ["name=James", "company=Apex"]
            String[] parts = pair.split("=", 2);            //  The 2 means "split into at most 2 pieces," so an "=" inside a value stays safe.
            String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            String value = parts.length == 2
                    ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "";     //  "? :" is a short if/else: if there IS a value, decode it; otherwise use "".
            fields.put(key, value);                         //  Save it in the dictionary.  (If a key shows up twice, the last one wins.)
        }

        return fields;
    }





    //  ------------------------------------------------------------------------
    //  escape(text)
    //
    //  WHAT IT DOES:
    //      Makes text SAFE to put inside a web page.
    //
    //  WHY?
    //      Characters like < and > have special meaning in HTML.  If someone typed a name like  <script>bad stuff</script>,
    //        the browser might RUN it as code!  (That attack is called XSS.)
    //      So we swap those characters for harmless "look-alike" codes that just display.
    //
    //  ORDER MATTERS:  "&" must be swapped FIRST.  Otherwise we'd break the "&" inside the codes we add afterward (like &lt;).
    //
    //  GIVES BACK:     the safe version of the text.
    //  ------------------------------------------------------------------------
    public static String escape(String text) {
        return text.replace("&", "&amp;")       //  &  becomes  &amp;   (do this one first!)
                .replace("<", "&lt;")           //  <  becomes  &lt;    ("less than")
                .replace(">", "&gt;")           //  >  becomes  &gt;    ("greater than")
                .replace("\"", "&quot;");       //  "  becomes  &quot;
    }
}
