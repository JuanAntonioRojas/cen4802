import org.junit.jupiter.api.Test;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

//  These tests check the /health self-check that the pipeline relies on to promote or roll back a release.
public class HealthPageTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 20);





    @Test
    public void aWorkingCrmReportsUp() {
        CRMService crm = new CRMService(Main.sampleLeads(TODAY));
        HealthPage.Result result = HealthPage.check(crm, TODAY);
        assertTrue(result.up(), result.detail());
    }





    @Test
    public void aCrashingDashboardReportsDown() {
        //  A pretend "bad release": the pipeline-health calculation throws an error.
        CRMService broken = new CRMService(Main.sampleLeads(TODAY)) {
            @Override
            public String pipelineHealth(LocalDate today) {
                throw new IllegalStateException("simulated bug");
            }
        };

        HealthPage.Result result = HealthPage.check(broken, TODAY);
        assertFalse(result.up());
        assertTrue(result.detail().contains("simulated bug"));
    }





    @Test
    public void jsonTextIsEscaped() {
        assertEquals("say \\\"hi\\\" \\\\ bye", HealthPage.jsonSafe("say \"hi\" \\ bye"));
        assertEquals("", HealthPage.jsonSafe(null));
    }
}
