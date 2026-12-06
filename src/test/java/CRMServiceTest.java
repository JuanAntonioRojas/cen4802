import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

//  These tests check the CRM rules before we try to improve the sorting algorithm.
public class CRMServiceTest {

    //  Make a small lead without setting up the web server or logging system.
    private Lead lead(int id, String stage, double value, double chance, LocalDate date) {
        return new Lead(id, "Contact " + id, "Example Co", stage, value, chance, date);
    }





    @Test
    public void onlyOpenLeadsCountAsActive() {
        LocalDate today = LocalDate.of(2026, 11, 16);
        List<Lead> leads = new ArrayList<>();
        leads.add(lead(1, "Qualified", 2000, .5, today));
        leads.add(lead(2, "Won/Closed", 3000, 1, null));
        leads.add(lead(3, "Lost/Closed", 4000, 0, null));

        CRMService crm = new CRMService(leads);
        assertEquals(1, crm.getActiveLeads().size());
        assertEquals(2000, crm.totalPipelineValue(), 0.001);
    }





    @Test
    public void theMostUrgentLeadComesFirst() {
        LocalDate today = LocalDate.of(2026, 11, 16);
        List<Lead> leads = new ArrayList<>();
        leads.add(lead(1, "New Lead", 100, .1, today.plusDays(2)));
        leads.add(lead(2, "Negotiation", 9000, .9, today.minusDays(1)));
        leads.add(lead(3, "Qualified", 500, .4, today.plusDays(1)));

        CRMService crm = new CRMService(leads);
        List<CRMService.ActionItem> order = crm.needsAction(today, 3);
        assertEquals(2, order.get(0).getLead().getId());
        assertEquals(3, order.size());
    }





    @Test
    public void weightedValueBreaksEqualScores() {
        LocalDate today = LocalDate.of(2026, 11, 16);
        List<Lead> leads = new ArrayList<>();
        leads.add(lead(1, "Qualified", 7000, .3, today.plusDays(3)));
        leads.add(lead(2, "Qualified", 7000, .8, today.plusDays(3)));

        CRMService crm = new CRMService(leads);
        List<CRMService.ActionItem> order = crm.needsAction(today, 2);
        assertEquals(2, order.get(0).getLead().getId());
        assertEquals(1, order.get(1).getLead().getId());
    }





    @Test
    public void twoLateFollowUpsMakePipelineAtRisk() {
        LocalDate today = LocalDate.of(2026, 11, 16);
        List<Lead> leads = new ArrayList<>();
        leads.add(lead(1, "Contacted", 500, .2, today.minusDays(1)));
        leads.add(lead(2, "Qualified", 700, .4, today.minusDays(2)));
        CRMService crm = new CRMService(leads);

        assertEquals("At Risk", crm.pipelineHealth(today));
    }
}
