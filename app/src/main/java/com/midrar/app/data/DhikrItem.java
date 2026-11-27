package com.midrar.app.data;

public class DhikrItem {
    public String id;
    public String category;
    public String arabicText;
    public String virtueTwoLines;
    public String meaning;
    public String source;
    public int targetDefault;
    public boolean isCustom;

    public DhikrItem() {}

    public DhikrItem(String id, String category, String arabicText, String virtueTwoLines, String meaning, String source, int targetDefault, boolean isCustom) {
        this.id = id;
        this.category = category;
        this.arabicText = arabicText;
        this.virtueTwoLines = virtueTwoLines;
        this.meaning = meaning;
        this.source = source;
        this.targetDefault = targetDefault;
        this.isCustom = isCustom;
    }
}
