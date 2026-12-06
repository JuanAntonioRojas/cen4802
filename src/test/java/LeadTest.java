import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

//  These tests make sure the lead input checks still work after the source cleanup.
public class LeadTest {

    @Test
    public void aNegativeDealValueIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Lead(1, "A", "B", "New Lead", -1, .5, null));
    }





    @Test
    public void aProbabilityAboveOneIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Lead(1, "A", "B", "New Lead", 100, 1.2, null));
    }





    @Test
    public void aMissingNameIsRejected() {
        assertThrows(NullPointerException.class,
                () -> new Lead(1, null, "B", "New Lead", 100, .5, null));
    }
}
