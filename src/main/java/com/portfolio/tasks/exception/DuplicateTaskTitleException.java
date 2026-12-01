package com.portfolio.tasks.exception;

public class DuplicateTaskTitleException extends RuntimeException {

    public DuplicateTaskTitleException(String title) {
        super("An active task already exists with title: " + title);
    }
}
