package com.auction.item;

public class Vehicle extends Item {
    private static final long serialVersionUID = 1L;

    private String make;
    private String model;
    private int year;

    public Vehicle(String name, int id, int price, int quantity, String make, String model, int year) {
        super(name, id, price, quantity);
        this.make = make;
        this.model = model;
        this.year = year;
    }

    public String getMake() {
        return make;
    }

    public String getModel() {
        return model;
    }

    public int getYear() {
        return year;
    }

}
