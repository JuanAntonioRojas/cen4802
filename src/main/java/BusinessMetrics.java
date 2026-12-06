//  ============================================================================
//  FILE: BusinessMetrics.java
//
//  OVERVIEW:
//      This class is a "scoreboard snapshot."  It grabs the important numbers
//      from CRMService ONE time and holds onto them, so the dashboard can show
//      them at the top of the page.
//
//      Think of it like taking a photo of a scoreboard: the photo doesn't
//      change, even if the game keeps going.
//  ============================================================================

//  This class stores the totals for the dashboard, so the page can get all the numbers from one place.
public class BusinessMetrics {
    private final int activeOpportunities;          //  How many deals are still open.
    private final double totalPipelineValue;        //  Total dollars of all open deals.
    private final double weightedPipelineValue;     //  Realistic dollars (value x chance) of open deals.
    private final double averageActiveDealValue;    //  Average size of one open deal.
    private final long wonCount;                    //  How many deals we won.  (Saved, but not shown on the page yet.)
    private final long lostCount;                   //  How many deals we lost.  (Saved, but not shown on the page yet.)





    //  ------------------------------------------------------------------------
    //  CONSTRUCTOR: BusinessMetrics(...)
    //
    //  WHAT IT DOES:   Fills in all six scoreboard numbers.
    //
    //  WHY "private"?
    //      Nobody outside this class can call "new BusinessMetrics(...)". They MUST use the from(...) method below instead.
    //      That way the numbers always come from the real CRM data, never typed in by hand.
    //  ------------------------------------------------------------------------

    private BusinessMetrics(int activeOpportunities, double totalPipelineValue, double weightedPipelineValue,
                            double averageActiveDealValue, long wonCount, long lostCount)
    {

        this.activeOpportunities = activeOpportunities;
        this.totalPipelineValue = totalPipelineValue;
        this.weightedPipelineValue = weightedPipelineValue;
        this.averageActiveDealValue = averageActiveDealValue;
        this.wonCount = wonCount;
        this.lostCount = lostCount;
    }





    //  ------------------------------------------------------------------------
    //  from(service)
    //
    //  WHAT IT DOES:
    //      The "camera."  It asks CRMService for each number, then builds the BusinessMetrics snapshot with them.
    //
    //  "static" means you call it on the class itself:  BusinessMetrics.from(service)    <-- no "new" needed.
    //
    //  GETS:           the CRMService that holds all the leads.
    //  GIVES BACK:     a finished BusinessMetrics snapshot.
    //  ------------------------------------------------------------------------

    public static BusinessMetrics from(CRMService service) {
        //  Ask CRMService for each total separately, then put those answers into a new BusinessMetrics object.
        int active = service.getActiveLeads().size();               //  .size() = "how many are in the list?"
        double pipeline = service.totalPipelineValue();
        double weighted = service.totalWeightedPipelineValue();
        double average = service.averageActiveDealValue();
        long won = service.countByStatus("Won/Closed") + service.countByStatus("Won");         //  Count both spellings of "won."
        long lost = service.countByStatus("Lost/Closed") + service.countByStatus("Lost");      //  Count both spellings of "lost."

        return new BusinessMetrics(active, pipeline, weighted, average, won, lost);     //  Click!  Snapshot taken.
    }





    //  ------------------------------------------------------------------------
    //  getActiveOpportunities()
    //
    //  WHAT IT DOES:   Gives back how many deals are still open.
    //  ------------------------------------------------------------------------
    public int getActiveOpportunities() {
        return activeOpportunities;
    }





    //  ------------------------------------------------------------------------
    //  getTotalPipelineValue()
    //
    //  WHAT IT DOES:   Gives back the total dollars of all open deals.
    //  ------------------------------------------------------------------------
    public double getTotalPipelineValue() {
        return totalPipelineValue;
    }





    //  ------------------------------------------------------------------------
    //  getWeightedPipelineValue()
    //
    //  WHAT IT DOES:   Gives back the realistic (weighted) dollars of open deals.
    //  ------------------------------------------------------------------------
    public double getWeightedPipelineValue() {
        return weightedPipelineValue;
    }





    //  ------------------------------------------------------------------------
    //  getAverageActiveDealValue()
    //
    //  WHAT IT DOES:   Gives back the average size of one open deal.
    //  ------------------------------------------------------------------------
    public double getAverageActiveDealValue() {
        return averageActiveDealValue;
    }





    //  ------------------------------------------------------------------------
    //  getWonCount()
    //
    //  WHAT IT DOES:   Gives back how many deals we won.
    //  ------------------------------------------------------------------------
    public long getWonCount() {
        return wonCount;
    }





    //  ------------------------------------------------------------------------
    //  getLostCount()
    //
    //  WHAT IT DOES:   Gives back how many deals we lost.
    //  ------------------------------------------------------------------------
    public long getLostCount() {
        return lostCount;
    }
}
