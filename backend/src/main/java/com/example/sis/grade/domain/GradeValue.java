package com.example.sis.grade.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** #60 PO scale/range invariant; never rounds user input. No transport or SQL contract. */
public record GradeValue(BigDecimal value) {
    public GradeValue {
        if(value==null || value.scale()>2 || value.signum()<0 || value.compareTo(new BigDecimal("100"))>0)
            throw new IllegalArgumentException("Grade must be between 0 and 100 with at most two decimal places");
        value=value.setScale(2,RoundingMode.UNNECESSARY);
    }
    @Override public String toString(){return "GradeValue[REDACTED]";}
}
