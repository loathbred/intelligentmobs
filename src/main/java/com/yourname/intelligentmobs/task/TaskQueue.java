package com.yourname.intelligentmobs.task;

import java.util.LinkedList;
import java.util.Queue;

public class TaskQueue {
    private Queue<WorkTask> tasks;

    public TaskQueue() {
        this.tasks = new LinkedList<>();
    }

    public void addTask(WorkTask task) {
        tasks.add(task);
    }

    public WorkTask getNextTask() {
        return tasks.poll();
    }

    public boolean hasTasks() {
        return !tasks.isEmpty();
    }

    public int size() {
        return tasks.size();
    }

    public void clear() {
        tasks.clear();
    }
}
