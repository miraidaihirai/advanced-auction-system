package com.auction.item;

public class Electronics extends Item {
    private static final long serialVersionUID = 1L;

    private String brand;
    private String model;
    private int warrantyPeriod; // tính theo tháng

    public Electronics(String name, int id, int price, int quantity, String brand, String model, int warrantyPeriod) {
        super(name, id, price, quantity);
        this.brand = brand;
        this.model = model;
        this.warrantyPeriod = warrantyPeriod;
    }

    public String getBrand() {
        return brand;
    }

    public String getModel() {
        return model;
    }

    public int getWarrantyPeriod() {
        return warrantyPeriod;
    }

}
