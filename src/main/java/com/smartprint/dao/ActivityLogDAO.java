package com.smartprint.dao;

import com.smartprint.database.LocalStore;
import com.smartprint.model.ActivityLog;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Local JSON Data Access Object for Activity_Logs event stream.
 */
public class ActivityLogDAO {
    public void log(Integer userId, Integer jobId, String eventType, String message, ActivityLog.Source source) {
        try {
            List<ActivityLog> logs = findRecent(500);
            long id = logs.stream().mapToLong(ActivityLog::getLogId).max().orElse(0) + 1;
            logs.add(new ActivityLog(id, userId, jobId, eventType, message, source, LocalDateTime.now()));
            LocalStore.saveList("activity.json", logs);
        } catch (Exception ignored) { }
    }

    public List<ActivityLog> findRecent(int limit) throws SQLException {
        List<ActivityLog> logs = LocalStore.loadList("activity.json", ActivityLog.class);
        return logs.stream().sorted(Comparator.comparing(ActivityLog::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(Math.max(1, limit)).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }
}
