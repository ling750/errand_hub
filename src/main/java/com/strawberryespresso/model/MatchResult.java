package com.strawberryespresso.model;

/**
 * One ranked recommendation from the deterministic Smart Matching scoring.
 * The subject is whichever side is being ranked: an errand for a runner
 * ("Recommended errands", runner view) — the older runner-for-errand
 * ranking is kept by the constructor but no longer surfaced in the UI.
 * Score and rank are backend-computed (never the LLM); the explanation
 * text may be rewritten by AIHelper.
 */
public class MatchResult {

    private Runner runner;        // set when ranking runners for an errand
    private Errand errand;        // set when ranking errands for a runner
    private double score;         // weighted score, computed in backend (no LLM)
    private String explanation;   // plain-language reason; AI may rewrite it

    /** Ranked runner for one errand (legacy requester-side matching). */
    public MatchResult(Runner runner, double score, String explanation) {
        this.runner = runner;
        this.score = score;
        this.explanation = explanation;
    }

    /** Ranked errand for one runner (runner-side matching). */
    public MatchResult(Errand errand, double score, String explanation) {
        this.errand = errand;
        this.score = score;
        this.explanation = explanation;
    }

    public Runner getRunner() { return runner; }
    public Errand getErrand() { return errand; }
    public double getScore() { return score; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
}
