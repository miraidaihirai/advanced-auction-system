package com.auction.item;

public class Art extends Item {
    private static final long serialVersionUID = 1L;

    private String artist;
    private String medium;
    private int yearCreated;

    public Art(String name, int id, int price, int quantity, String artist, String medium, int yearCreated) {
        super(name, id, price, quantity);
        this.artist = artist;
        this.medium = medium;
        this.yearCreated = yearCreated;
    }

    public String getArtist() {
        return artist;
    }

    public String getMedium() {
        return medium;
    }

    public int getYearCreated() {
        return yearCreated;
    }

}
