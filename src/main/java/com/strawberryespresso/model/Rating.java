package com.strawberryespresso.model;

/** Rating and short review a Requester leaves for a Runner after completion. */
public class Rating {

    private String errandId;
    private String runnerId;
    private int stars;       // 1..5, validated by RatingController
    private String comment;

    public Rating(String errandId, String runnerId, int stars, String comment) {
        this.errandId = errandId;
        this.runnerId = runnerId;
        this.stars = stars;
        this.comment = comment;
    }

    public String getErrandId() { return errandId; }
    public String getRunnerId() { return runnerId; }
    public int getStars() { return stars; }
    public String getComment() { return comment; }
}
