package com.biharibazaar.api.report.service;

import com.biharibazaar.api.report.domain.RangePreset;
import com.biharibazaar.api.report.dto.DashboardResponse;

import java.time.LocalDate;

public interface DashboardService {

    DashboardResponse dashboard(RangePreset range, LocalDate from, LocalDate to);
}
