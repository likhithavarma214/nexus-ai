package com.nexusai.activity;

import org.springframework.stereotype.Service;

@Service
public class ActivityLogService {
    private final ActivityRepository repository;
    public ActivityLogService(ActivityRepository repository) { this.repository = repository; }

    public void record(String workspaceId, String title, String detail, String type) {
        record(workspaceId, title, detail, type, null);
    }

    public void record(String workspaceId, String title, String detail, String type, String actor) {
        repository.save(new ActivityRecord(workspaceId, title, detail, type, actor));
    }
}
