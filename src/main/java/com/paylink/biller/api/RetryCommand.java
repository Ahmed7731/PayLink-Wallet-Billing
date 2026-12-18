package com.paylink.biller.api;

/** Command that can be executed to re-query a biller status (FR-13). */
public interface RetryCommand {

    void execute();
}