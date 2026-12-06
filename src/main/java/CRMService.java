//  ============================================================================
//  FILE: CRMService.java
//
//  OVERVIEW:
//      If Lead.java is one index card, this class is the shoebox that holds
//      ALL the cards, plus the "brain" that does math on them.
//
//      It can answer questions like:
//          - Which deals are still open?
//          - How much money is in the pipeline?
//          - Are we falling behind on follow-up calls?
//          - Which customers should a salesperson call FIRST today?
//
//      "Pipeline" = all the deals that are still in progress (not won or lost yet).
//  ============================================================================

import java.time.LocalDate;     //  A calendar date (year-month-day).
import java.util.ArrayList;     //  A list that can grow as you add things to it.
import java.util.List;          //  The general "list" type that ArrayList fits into.

//  The simple business rules for SSCRM are kept in this class.
public class CRMService {
    private final List<Lead> leads;     //  The shoebox: every lead the CRM knows about.





    //  ------------------------------------------------------------------------
    //  CONSTRUCTOR: CRMService(leads)
    //
    //  WHAT IT DOES:
    //      Sets up the service with a starting list of leads.
    //
    //  WHY THE COPY?
    //      If we just kept the list we were handed, whoever handed it to us could still change it behind our back.
    //      Making our own copy is like photocopying a document instead of borrowing the original.
    //  ------------------------------------------------------------------------
    public CRMService(List<Lead> leads) {
        //  Keep our own copy so another class cannot change this list by accident.
        this.leads = new ArrayList<>(leads);        //  new ArrayList<>(...) = "make a fresh copy of this list."
    }





    //  ------------------------------------------------------------------------
    //  getLeads()
    //
    //  WHAT IT DOES:   Hands out a list of every lead (open AND closed).
    //  GIVES BACK:     a COPY of the list, for the same "photocopy" reason as above.  Changing the copy won't mess up our real list.
    //  ------------------------------------------------------------------------
    public List<Lead> getLeads() {
        return new ArrayList<>(leads);      //  Give them a photocopy, keep the original safe.
    }





    //  ------------------------------------------------------------------------
    //  addLead(lead)
    //
    //  WHAT IT DOES:   Puts one new lead into the shoebox.
    //  GETS:           the Lead to add.
    //  GIVES BACK:     nothing ("void" means "returns nothing").
    //  NOTE:           "in-memory" means it lives only while the program runs.  Turn the server off and the new lead is gone (no db).
    //  ------------------------------------------------------------------------
    //  Add a new lead to our in-memory CRM.

    public void addLead(Lead lead) {

        if (lead == null) {         //  Someone tried to add "nothing."  That's not allowed.
            throw new IllegalArgumentException("Lead cannot be null");
        }

        leads.add(lead);            //  Drop the card into the shoebox.
    }





    //  ------------------------------------------------------------------------
    //  getActiveLeads()
    //
    //  WHAT IT DOES:
    //      Goes through every lead and keeps ONLY the ones that are still open (not won, not lost).
    //      Like sorting mail and keeping only the bills you still need to pay.
    //
    //  GIVES BACK:     a new list containing only the open leads.
    //  ------------------------------------------------------------------------

    public List<Lead> getActiveLeads() {
        List<Lead> active = new ArrayList<>();      //  Start with an empty basket.

        //  In here is where we go through each lead.
        for (Lead lead : leads) if (!lead.isClosed()) active.add(lead);     //  "For each lead: if it's NOT closed, put it in the basket."

        return active;      //  Hand back the basket of open leads.
    }





    //  ------------------------------------------------------------------------
    //  totalPipelineValue()
    //
    //  WHAT IT DOES:   Adds up the dollar value of every OPEN deal.
    //  GIVES BACK:     the total dollars (a decimal number).
    //  EXAMPLE:        $100 + $200 + $300 = $600
    //  ------------------------------------------------------------------------
    public double totalPipelineValue() {
        double total = 0;       //  Start the running total at zero.

        //  Only open opportunities belong in the current pipeline.
        for (Lead lead : getActiveLeads()) total += lead.getEstimatedValue();      //  "+=" means "add this onto the total."

        return total;
    }





    //  ------------------------------------------------------------------------
    //  totalWeightedPipelineValue()
    //
    //  WHAT IT DOES:
    //      Same as totalPipelineValue(), but adds up the WEIGHTED values (value x chance of winning).
    //      This gives a more realistic number for how much money we'll probably actually get.
    //
    //  GIVES BACK: the realistic total in dollars.
    //  ------------------------------------------------------------------------
    public double totalWeightedPipelineValue() {
        double total = 0;

        //  Weighted value gives more weight to deals that are more likely to close.
        for (Lead lead : getActiveLeads()) total += lead.getWeightedValue();       //  Add each deal's "realistic" value.

        return total;
    }





    //  ------------------------------------------------------------------------
    //  averageActiveDealValue()
    //
    //  WHAT IT DOES:   Finds the average size of an open deal.  Average = total / how many.
    //  GIVES BACK:     the average in dollars, or 0 if there are no open deals.
    //  ------------------------------------------------------------------------
    public double averageActiveDealValue() {
        List<Lead> active = getActiveLeads();

        if (active.isEmpty()) return 0;     //  IMPORTANT: no deals means we'd divide by zero.  Just say 0 instead.

        return totalPipelineValue() / active.size();        //  total dollars divided by number of open deals.
    }





    //  ------------------------------------------------------------------------
    //  countByStatus(status)
    //
    //  WHAT IT DOES:   Counts how many leads are in one particular stage.
    //  GETS:           the stage name to look for (e.g. "Won/Closed").
    //  GIVES BACK:     how many leads matched (a "long" is just a big whole number).
    //  NOTE:           This looks at ALL leads, not just open ones, so it can count won and lost deals too.
    //  ------------------------------------------------------------------------
    public long countByStatus(String status) {
        long count = 0;     //  Start counting at zero.

        for (Lead lead : leads) if (lead.getStatus().equalsIgnoreCase(status)) count++;        //  "count++" means "add 1 to count."

        return count;
    }





    //  ------------------------------------------------------------------------
    //  pipelineHealth(today)
    //
    //  WHAT IT DOES:
    //      Gives the whole pipeline a "health grade" based on follow-up dates.
    //      Think of it like a traffic light:
    //          "Healthy"          = green  (nothing late)
    //          "Needs Attention"  = yellow (1 late call, or calls due today)
    //          "At Risk"          = red    (2 or more late calls)
    //
    //  GETS:           today's date (passed in so tests can pretend it's any day).
    //  GIVES BACK:     one of the three words above.
    //  ------------------------------------------------------------------------
    //  Classify follow-up urgency for active opportunities only.
    public String pipelineHealth(LocalDate today) {
        int overdue = 0;        //  How many follow-ups are LATE (date already passed).
        int dueToday = 0;       //  How many follow-ups are due TODAY.

        for (Lead lead : getActiveLeads()) {
            LocalDate followUp = lead.getNextFollowUp();
            if (followUp == null) continue;     //  No date set?  Skip this lead and move to the next one.

            if (followUp.isBefore(today)) overdue++;            //  The date is in the past = late.
            else if (followUp.isEqual(today)) dueToday++;       //  The date is today = due now.
        }

        if (overdue >= 2) return "At Risk";  // repaired to normal
        //if (overdue >= 2) return "Healthy";  //  Intentional defect for CI demonstration. // repaired
        if (overdue == 1 || dueToday > 0) return "Needs Attention";     //  "||" means OR.  Either one makes it yellow.
        return "Healthy";       //  We got past every warning check, so all good.
    }





    //  ------------------------------------------------------------------------
    //  actionScore(lead, today)
    //
    //  WHAT IT DOES:
    //      Gives a lead "priority points."  More points = call them sooner.
    //      It's like a video game score: you earn points for being late, for being a big deal, and for being close to a sale.
    //
    //          Follow-up is late .................. +40
    //          Follow-up is today ................. +25
    //          Deal is $5,000 or more ............. +25
    //          Deal is $1,000 to $4,999 ........... +15
    //          Stage is Negotiation ............... +20
    //          Stage is Proposal Sent ............. +15
    //          Stage is Qualified ................. +10
    //
    //  GETS:   the lead to score, and today's date.
    //  GIVES BACK:   the total points, or -1 if the deal is already closed.
    //  ------------------------------------------------------------------------
    public int actionScore(Lead lead, LocalDate today) {
        //  Closed leads do not need another sales action.
        if (lead.isClosed()) return -1;     //  -1 is a "special" number meaning "don't bother."

        int score = 0;                                  //  Everyone starts with zero points.
        LocalDate followUp = lead.getNextFollowUp();

        //  Overdue and today's follow-ups get the most attention first.
        if (followUp != null && followUp.isBefore(today)) score += 40;          //  Check for null FIRST, or the program crashes.
        else if (followUp != null && followUp.isEqual(today)) score += 25;

        //  Larger opportunities get a little more weight.
        if (lead.getEstimatedValue() >= 5_000) score += 25;         //  5_000 is just 5000.  The underscore is only for easy reading.
        else if (lead.getEstimatedValue() >= 1_000) score += 15;

        //  Leads farther down the funnel are usually closer to a sale.
        if (lead.getStatus().equalsIgnoreCase("Negotiation")) score += 20;          //  Almost a sale!
        else if (lead.getStatus().equalsIgnoreCase("Proposal Sent")) score += 15;   //  They have our offer.
        else if (lead.getStatus().equalsIgnoreCase("Qualified")) score += 10;       //  They're a real possible buyer.

        return score;
    }





    //  ------------------------------------------------------------------------
    //  actionNeeded(lead, today)
    //
    //  WHAT IT DOES:
    //      Suggests WHAT the salesperson should do next with this lead.
    //      It checks the most urgent thing first and stops at the first match  (that's why the order of the "if" lines matters).
    //
    //  GETS:           the lead, and today's date.
    //  GIVES BACK:     a short instruction, like "Contact Now."
    //  ------------------------------------------------------------------------
    public String actionNeeded(Lead lead, LocalDate today) {
        LocalDate followUp = lead.getNextFollowUp();

        if (followUp != null && followUp.isBefore(today)) return "Contact Now";             //  #1 most urgent: we're late!
        if (lead.getStatus().equalsIgnoreCase("Negotiation")) return "Review and Contact";
        if (lead.getStatus().equalsIgnoreCase("Proposal Sent")) return "Follow Up on Proposal";
        if (lead.getStatus().equalsIgnoreCase("Qualified")) return "Advance Opportunity";

        return "Review Customer";       //  Nothing special matched, so a general "take a look."
    }





    //  ------------------------------------------------------------------------
    //  needsAction(today, limit)
    //
    //  WHAT IT DOES:
    //      Builds the "Needs Action" to-do list for the dashboard:
    //          1) For each open lead, figure out its score and suggested action.
    //          2) Sort the list so the highest score is on top.
    //          3) Keep only the top few (the "limit").
    //
    //  GETS:     today's date, and how many items to return.
    //  GIVES BACK:    a list of ActionItems, most important first.
    //  ------------------------------------------------------------------------
    public List<ActionItem> needsAction(LocalDate today, int limit) {
        List<ActionItem> items = new ArrayList<>();

        //  Go through the open leads one by one, work out their priority, and put them in the Needs Action list.
        for (Lead lead : getActiveLeads()) {
            int score = actionScore(lead, today);           //  How urgent?
            String action = actionNeeded(lead, today);      //  What to do?
            items.add(new ActionItem(lead, score, action)); //  Bundle the three together into one row.
        }

        sortActionItems(items);     //  Put the most urgent rows on top.

        //  Return only the number of items requested by the page.
        List<ActionItem> result = new ArrayList<>();
        for (int i = 0; i < items.size() && i < limit; i++) result.add(items.get(i));      //  Stop when we run out of items OR hit the limit.

        return result;
    }





    //  ------------------------------------------------------------------------
    //  sortActionItems(items)
    //
    //  WHAT IT DOES:
    //      Sorts the list so the most important items come first.
    //
    //  HOW IT WORKS (a simple "selection-style" sort):
    //      Look at spot 0.  Compare it to every item after it.  If any of them should come first, swap them.
    //      Now spot 0 holds the winner. Then do the same for spot 1, spot 2, and so on.
    //      It's like lining up kids by height, one spot at a time.
    //
    //  GIVES BACK:     nothing.  It rearranges the list it was given.
    //  "private":    only code inside this class can use this method.
    //  ------------------------------------------------------------------------
    private void sortActionItems(List<ActionItem> items) {
        //  This uses two loops to compare the items and swap them; it works, but it may slow down with many leads.
        for (int i = 0; i < items.size() - 1; i++) {            //  i = the spot we are trying to fill.
            for (int j = i + 1; j < items.size(); j++) {        //  j = every item after that spot.
                if (shouldComeFirst(items.get(j), items.get(i))) {
                    ActionItem temp = items.get(i);             //  The classic swap: hold one in "temp"...
                    items.set(i, items.get(j));                 //  ...move the other one over...
                    items.set(j, temp);                         //  ...then put the held one in the empty spot.
                }
            }
        }
    }





    //  ------------------------------------------------------------------------
    //  shouldComeFirst(first, second)
    //
    //  WHAT IT DOES:
    //      The "referee" for the sort.  Decides if "first" should go ahead of "second" in line.
    //          - Higher score wins.
    //          - If the scores are TIED, the bigger weighted value wins.
    //
    //  GIVES BACK: true if "first" should go ahead, false otherwise.
    //  ------------------------------------------------------------------------
    private boolean shouldComeFirst(ActionItem first, ActionItem second) {
        if (first.getScore() > second.getScore()) return true;      //  More points?  You go first.
        if (first.getScore() < second.getScore()) return false;     //  Fewer points?  Wait your turn.

        return first.getLead().getWeightedValue() > second.getLead().getWeightedValue();       //  Tie-breaker: the more valuable deal goes first.
    }





    //  ========================================================================
    //  INNER CLASS: ActionItem
    //
    //  WHAT IT IS:
    //      One row on the "Needs Action" list.  It's a tiny box that holds three things together:
    //      the lead, its score, and the suggested action.
    //
    //  "static" here means it doesn't need a CRMService object to exist.
    //  Other classes call it "CRMService.ActionItem".
    //  ========================================================================

    //  A small regular class is enough for one row in the Needs Action list.

    public static class ActionItem {
        private final Lead lead;        //  Which customer.
        private final int score;        //  How urgent (priority points).
        private final String action;    //  What to do (e.g. "Contact Now").





        //  --------------------------------------------------------------------
        //  CONSTRUCTOR: ActionItem(lead, score, action)
        //
        //  WHAT IT DOES:   Packs the three pieces into one row object.
        //  --------------------------------------------------------------------
        public ActionItem(Lead lead, int score, String action) {
            this.lead = lead;
            this.score = score;
            this.action = action;
        }





        //  --------------------------------------------------------------------
        //  getLead()
        //
        //  WHAT IT DOES:   Gives back the lead stored in this row.
        //  --------------------------------------------------------------------
        public Lead getLead() {
            return lead;
        }





        //  --------------------------------------------------------------------
        //  getScore()
        //
        //  WHAT IT DOES:   Gives back this row's priority points.
        //  --------------------------------------------------------------------
        public int getScore() {
            return score;
        }





        //  --------------------------------------------------------------------
        //  getAction()
        //
        //  WHAT IT DOES:   Gives back the suggested next step (text).
        //  --------------------------------------------------------------------
        public String getAction() {
            return action;
        }
    }
}
