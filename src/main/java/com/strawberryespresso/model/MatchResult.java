package com.strawberryespresso.model;

/** Result of the deterministic Smart Runner Matching scoring for one runner. */
public class MatchResult {

    private Runner runner;
    private double score;          // weighted score, computed in backend (no LLM)
    private String explanation;    // plain-language reason (AI-generated in Phase 3)

    public MatchResult(Runner runner, double score, String explanation) {
        this.runner = runner;
        this.score = score;
        this.explanation = explanation;
    }

    public Runner getRunner() { return runner; }
    public double getScore() { return score; }
    public String getExplanation() { return explanation; }
}
