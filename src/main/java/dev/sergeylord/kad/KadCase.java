package dev.sergeylord.kad;

import java.util.List;

/** Дело из списка КАД + поля с карточки (дата/время заседания, зал, сумма иска, документы). */
public record KadCase(
        String caseId,
        String caseNumber,
        String caseType,
        String courtName,
        String judge,
        String date,
        List<Party> plaintiffs,
        List<Party> respondents,
        String nextHearingDate,
        String nextHearingTime,
        String hearingHall,
        String claimSum,
        String documents,
        /** Абсолютный путь к первому PDF (для гиперссылки в Excel), иначе пусто. */
        String documentsLink
) {
    public KadCase withCardDetails(
            String hearingDate,
            String hearingTime,
            String hearingHall,
            String claimSum,
            String documents,
            String documentsLink
    ) {
        return new KadCase(
                caseId, caseNumber, caseType, courtName, judge, date,
                plaintiffs, respondents,
                hearingDate == null ? "" : hearingDate,
                hearingTime == null ? "" : hearingTime,
                hearingHall == null ? "" : hearingHall,
                claimSum == null ? "" : claimSum,
                documents == null ? "" : documents,
                documentsLink == null ? "" : documentsLink
        );
    }

    /** Есть ли дата или время следующего заседания. */
    public boolean hasNextHearing() {
        return (nextHearingDate != null && !nextHearingDate.isBlank())
                || (nextHearingTime != null && !nextHearingTime.isBlank());
    }
}
