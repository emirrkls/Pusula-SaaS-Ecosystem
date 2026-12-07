package com.pusula.backend.entity;
public enum JobType {
    INSTALLATION, MAINTENANCE, REPAIR, SURVEY, OTHER;
    public boolean canPlanMaintenance(){return this==INSTALLATION || this==MAINTENANCE;}
}
