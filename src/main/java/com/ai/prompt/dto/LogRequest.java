package com.ai.prompt.dto;

public class LogRequest {
    private String logContent;

    public LogRequest() {
    }

    public LogRequest(String logContent) {
        this.logContent = logContent;
    }

    public String getLogContent() {
        return logContent;
    }

    public void setLogContent(String logContent) {
        this.logContent = logContent;
    }
}

