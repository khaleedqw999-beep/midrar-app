package com.midrar.app.data;

public class OasisItem {
    public String id;
    public String name;
    public String category; // tree, water, lantern, wildlife, flora, sky
    public int cost;
    public String description;

    public OasisItem() {}

    public OasisItem(String id, String name, String category, int cost, String description) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.cost = cost;
        this.description = description;
    }
}
