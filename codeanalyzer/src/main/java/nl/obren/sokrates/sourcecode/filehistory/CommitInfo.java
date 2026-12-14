/*
 * Copyright (c) 2020 Željko Obrenović. All rights reserved.
 */

package nl.obren.sokrates.sourcecode.filehistory;

public class CommitInfo {
    private String id = "";
    private String date = "";
    private String email = "";
    // Lines added/deleted by this commit for this file (from the optional churn columns of
    // git-history.txt). 0 for histories without churn data.
    private int linesAdded = 0;
    private int linesDeleted = 0;

    public CommitInfo() {
    }

    public CommitInfo(String id, String date) {
        this.id = date + " " + id;
        this.date = date;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public int getLinesAdded() {
        return linesAdded;
    }

    public void setLinesAdded(int linesAdded) {
        this.linesAdded = linesAdded;
    }

    public int getLinesDeleted() {
        return linesDeleted;
    }

    public void setLinesDeleted(int linesDeleted) {
        this.linesDeleted = linesDeleted;
    }
}
