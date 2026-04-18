package com.ai.prompt.dto;

public class LogResponse {
    private String summary;
    private String rootCause;
    private String suggestion;
    private String status;

    public LogResponse() {
    }

    public LogResponse(String summary, String rootCause, String suggestion, String status) {
        this.summary = summary;
        this.rootCause = rootCause;
        this.suggestion = suggestion;
        this.status = status;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getRootCause() {
        return rootCause;
    }

    public void setRootCause(String rootCause) {
        this.rootCause = rootCause;
    }

    public String getSuggestion() {
        return suggestion;
    }

    public void setSuggestion(String suggestion) {
        this.suggestion = suggestion;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}

