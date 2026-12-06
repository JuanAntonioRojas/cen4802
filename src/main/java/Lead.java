//  ============================================================================
//  FILE: Lead.java
//
//  OVERVIEW:
//      A "lead" is a possible customer.  Somebody who MIGHT buy from us.
//      This class is like an index card.  Each card holds the facts about one
//      possible customer: who they are, what company, how much money the deal
//      is worth, how likely they are to buy, and when we should call them next.
//
//      Once a card is filled out, it can never be changed (every field is
//      "final").  If something changes, you make a brand new card.
//  ============================================================================

import java.time.LocalDate;     //  LocalDate = a calendar date with no time (like 2026-10-26).
import java.util.Objects;        //  Java's built-in helpers for common object checks (like "is this null?").

//  This class holds the information for one sales lead in SSCRM.
public class Lead {
    private final int id;                       //  The lead's number, like a ticket number (1, 2, 3...).
    private final String name;                  //  The person we are talking to (e.g. "James Smith").
    private final String company;               //  The company they work for (e.g. "Apex Solutions").
    private final String status;                //  Where the deal is right now (e.g. "Negotiation").
    private final double estimatedValue;        //  How many dollars the deal is worth if they say yes.
    private final double probability;           //  Chance they say yes, as a decimal: 0.80 means 80%.
    private final LocalDate nextFollowUp;       //  The date we should contact them next.  Can be null (no date).





    //  ------------------------------------------------------------------------
    //  CONSTRUCTOR: Lead(...)
    //
    //  WHAT IT DOES:
    //      Builds a brand new lead "index card."  Before it fills in the card, it checks that the information makes sense.
    //      If something is wrong, it refuses to build the card and throws an error instead.
    //
    //  GETS (inputs):  all seven facts about the lead.
    //  GIVES BACK:     a finished Lead object (constructors don't "return").
    //  ------------------------------------------------------------------------

    public Lead(int id, String name, String company, String status,
                double estimatedValue, double probability, LocalDate nextFollowUp) {

        //  A sale cannot be worth a negative amount here, so we reject the lead before saving anything incorrect.
        if (estimatedValue < 0) throw new IllegalArgumentException("estimatedValue cannot be negative");     //  -$500 deal?  Nope.  Stop right here.

        //  Probability is stored as a decimal from 0 to 1.
        if (probability < 0 || probability > 1) throw new IllegalArgumentException("probability must be between 0 and 1");     //  0 = never, 1 = for sure.  1.5 makes no sense.

        //  Everything passed the checks, so now we copy the inputs into the card.
        //  "this.id" means "the id that belongs to THIS card."   plain "id" means "the id that was just handed to us."
        this.id = id;

        //  These three text fields are required.  null = "nothing at all."
        //  Objects.requireNonNull(x, message) is Java's built-in null check: it hands x right back if it's there,
        //  or stops with a NullPointerException (carrying our message) if it's null.
        this.name = Objects.requireNonNull(name, "name cannot be null");             //  Every lead needs a name...
        this.company = Objects.requireNonNull(company, "company cannot be null");    //  ...and a company...
        this.status = Objects.requireNonNull(status, "status cannot be null");       //  ...and a status.
        this.estimatedValue = estimatedValue;
        this.probability = probability;
        this.nextFollowUp = nextFollowUp;       //  Notice: no null check here.  A lead is allowed to have no follow-up date.
    }





    //  ------------------------------------------------------------------------
    //  getId()
    //
    //  WHAT IT DOES:   Tells you the lead's ID number.
    //  WHY "get":      The fields are "private" (locked inside the class), so other classes have to ask politely with a "getter."
    //  GIVES BACK:     the id (a whole number).
    //  ------------------------------------------------------------------------
    public int getId() {
        return id;
    }





    //  ------------------------------------------------------------------------
    //  getName()
    //
    //  WHAT IT DOES:   Tells you the contact person's name.
    //  GIVES BACK:     the name (text).
    //  ------------------------------------------------------------------------
    public String getName() {
        return name;
    }





    //  ------------------------------------------------------------------------
    //  getCompany()
    //
    //  WHAT IT DOES:   Tells you which company the lead works for.
    //  GIVES BACK:     the company name (text).
    //  ------------------------------------------------------------------------
    public String getCompany() {
        return company;
    }





    //  ------------------------------------------------------------------------
    //  getStatus()
    //
    //  WHAT IT DOES:   Tells you what stage the deal is in (New Lead, Contacted, Qualified, Negotiation, etc.).
    //  GIVES BACK:     the status (text).
    //  ------------------------------------------------------------------------
    public String getStatus() {
        return status;
    }





    //  ------------------------------------------------------------------------
    //  getEstimatedValue()
    //
    //  WHAT IT DOES:   Tells you how many dollars the deal is worth.
    //  GIVES BACK:     the dollar amount (a decimal number).
    //  ------------------------------------------------------------------------
    public double getEstimatedValue() {
        return estimatedValue;
    }





    //  ------------------------------------------------------------------------
    //  getProbability()
    //
    //  WHAT IT DOES:   Tells you the chance the customer will buy.
    //  GIVES BACK:     a decimal from 0 to 1 (0.45 means 45%).
    //  ------------------------------------------------------------------------
    public double getProbability() {
        return probability;
    }





    //  ------------------------------------------------------------------------
    //  getNextFollowUp()
    //
    //  WHAT IT DOES:   Tells you the next date we should contact this lead.
    //  GIVES BACK:     a date, OR null if no date was set.
    //  CAREFUL:        Whoever calls this must check for null before using it!
    //  ------------------------------------------------------------------------
    public LocalDate getNextFollowUp() {
        return nextFollowUp;
    }





    //  ------------------------------------------------------------------------
    //  getWeightedValue()
    //
    //  WHAT IT DOES:
    //      Calculates what the deal is "really" worth when you count the chance that it might not happen.
    //      It's like a realistic guess instead of a hopeful one.
    //
    //  GIVES BACK:     value multiplied by probability (a decimal number).
    //  ------------------------------------------------------------------------
    public double getWeightedValue() {
        //  Example: $10,000 at 50% gives a weighted value of $5,000.
        return estimatedValue * probability;        //  Simple math: dollars x chance.
    }





    //  ------------------------------------------------------------------------
    //  isClosed()
    //
    //  WHAT IT DOES:
    //      Answers a yes/no question: "Is this deal finished?" A deal is finished if we either WON it or LOST it.
    //
    //  GIVES BACK:     true  = the deal is done (won or lost)
    //                  false = the deal is still open (we're still working on it)
    //
    //  NOTE: equalsIgnoreCase means "WON", "won", and "Won" all count the same.
    //  ------------------------------------------------------------------------
    public boolean isClosed() {
        //  A lead marked Won or Lost is finished, so we do not count it as an opportunity that still needs work.
        if (status.equalsIgnoreCase("Won/Closed")) return true;      //  The official "won" stage name.
        if (status.equalsIgnoreCase("Lost/Closed")) return true;     //  The official "lost" stage name.
        if (status.equalsIgnoreCase("Won")) return true;             //  A shorter spelling, just in case.
        if (status.equalsIgnoreCase("Lost")) return true;            //  A shorter spelling, just in case.

        return false;       //  None of the "closed" words matched, so the deal is still open.
    }
}
