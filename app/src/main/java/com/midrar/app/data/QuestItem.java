package com.midrar.app.data;

public class QuestItem {
    public String id;
    public String title;
    public String description;
    public int target;
    public int current;
    public int rewardRaindrops;
    public boolean isCompleted;
    public boolean isClaimed;

    public QuestItem() {}

    public QuestItem(String id, String title, String description, int target, int rewardRaindrops) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.target = target;
        this.current = 0;
        this.rewardRaindrops = rewardRaindrops;
        this.isCompleted = false;
        this.isClaimed = false;
    }
}
