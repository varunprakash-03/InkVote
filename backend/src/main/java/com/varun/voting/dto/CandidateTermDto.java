package com.varun.voting.dto;

import com.varun.voting.model.CandidateTerm;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** No endYear means the candidate still holds the office. */
public record CandidateTermDto(
        @NotBlank @Size(max = 150) String office,
        @NotNull @Min(1900) @Max(2100) Integer startYear,
        @Min(1900) @Max(2100) Integer endYear,
        @Size(max = 2000) String workDone) {

    @AssertTrue(message = "end year must not be before the start year")
    boolean isYearRangeValid() {
        return startYear == null || endYear == null || endYear >= startYear;
    }

    CandidateTerm toModel() {
        return new CandidateTerm(office.strip(), startYear, endYear, workDone);
    }

    static CandidateTermDto from(CandidateTerm t) {
        return new CandidateTermDto(t.office(), t.startYear(), t.endYear(), t.workDone());
    }
}
