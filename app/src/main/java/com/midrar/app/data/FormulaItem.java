package com.midrar.app.data;

public class FormulaItem {
    public String id;
    public String name;
    public String text;
    public String virtue;
    public int unlockCount;

    public FormulaItem() {}

    public FormulaItem(String id, String name, String text, String virtue, int unlockCount) {
        this.id = id;
        this.name = name;
        this.text = text;
        this.virtue = virtue;
        this.unlockCount = unlockCount;
    }
}
