import org.junit.jupiter.api.Test;
import java.net.InetAddress;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

//  These tests check the shared helpers, especially the "who may visit" rule the Docker container depends on.
public class HttpUtilTest {

    @Test
    public void thisComputerIsAlwaysAllowed() throws Exception {
        assertTrue(HttpUtil.isAllowedAddress(InetAddress.getByName("127.0.0.1"), false));
        assertTrue(HttpUtil.isAllowedAddress(InetAddress.getByName("127.0.0.1"), true));
    }





    @Test
    public void dockerNetworkIsAllowedOnlyWhenTrusted() throws Exception {
        InetAddress dockerGateway = InetAddress.getByName("172.17.0.1");      //  Where requests come from inside a container.
        assertFalse(HttpUtil.isAllowedAddress(dockerGateway, false));
        assertTrue(HttpUtil.isAllowedAddress(dockerGateway, true));
    }





    @Test
    public void publicAddressesAreNeverAllowed() throws Exception {
        assertFalse(HttpUtil.isAllowedAddress(InetAddress.getByName("8.8.8.8"), true));
    }





    @Test
    public void formFieldsAreDecoded() {
        Map<String, String> fields = HttpUtil.parseForm("name=Ann+Lee&company=R%26D&empty=");
        assertEquals("Ann Lee", fields.get("name"));
        assertEquals("R&D", fields.get("company"));
        assertEquals("", fields.get("empty"));
    }
}
