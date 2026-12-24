package com.healthos.healthos.service;

import com.healthos.healthos.config.HealthosProperties;
import com.healthos.healthos.dto.DashboardResponse;
import com.healthos.healthos.dto.DashboardResponse.NextStep;
import com.healthos.healthos.dto.DashboardResponse.ScoreFactor;
import com.healthos.healthos.dto.FlaggedValue;
import com.healthos.healthos.service.HealthSnapshot.Snapshot;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final HealthSnapshot healthSnapshot;
    private final HealthosProperties properties;

    public DashboardService(HealthSnapshot healthSnapshot, HealthosProperties properties) {
        this.healthSnapshot = healthSnapshot;
        this.properties = properties;
    }

    public DashboardResponse dashboard() {
        Snapshot snapshot = healthSnapshot.take();
        List<ScoreFactor> factors = factors(snapshot);
        int score = Math.max(0, 100 + factors.stream().mapToInt(ScoreFactor::points).sum());
        return new DashboardResponse(
                score,
                !snapshot.isEmpty(),
                factors,
                nextStep(snapshot),
                snapshot.medicines(),
                snapshot.latestReport(),
                snapshot.latestWater(),
                properties.disclaimer()
        );
    }

    /** Starts at 100 and only loses points for something the user can follow up on. */
    private static List<ScoreFactor> factors(Snapshot snapshot) {
        List<ScoreFactor> factors = new ArrayList<>();
        for (FlaggedValue value : snapshot.outside().stream().limit(4).toList()) {
            factors.add(new ScoreFactor(Wording.marker(value.name()) + " is " + value.status().toLowerCase(), -15));
        }
        snapshot.notCompared().stream().filter(FlaggedValue::needsAdviceToday).limit(4)
                .forEach(value -> factors.add(new ScoreFactor(Wording.marker(value.name()) + " is far outside its range", -15)));
        if (snapshot.waterProblem().isPresent()) {
            factors.add(new ScoreFactor("Latest water result needs attention", -10));
        }
        return factors;
    }

    static NextStep nextStep(Snapshot snapshot) {
        if (snapshot.isEmpty()) {
            return new NextStep("Start with one scan",
                    "Add a medicine, a blood report or a water reading. Your next step will show up here.",
                    "medicine", "Add a medicine");
        }
        Optional<FlaggedValue> urgent = snapshot.outside().stream().filter(FlaggedValue::needsAdviceToday).findFirst();
        if (urgent.isPresent() && !snapshot.measuredAt(urgent.get()).isBefore(Instant.now().minus(14, ChronoUnit.DAYS))) {
            return new NextStep("Get medical advice today about your " + Wording.markerInSentence(urgent.get().name()),
                    "Your latest reading was " + Wording.amount(urgent.get()) + ", far outside the reference range. "
                            + "If the number is right, contact a doctor or urgent care today. If you feel unwell, call emergency services.",
                    "summary", "Prepare summary");
        }
        Optional<FlaggedValue> urgentInAnyUnit = snapshot.notCompared().stream().filter(FlaggedValue::needsAdviceToday).findFirst();
        if (urgentInAnyUnit.isPresent() && !snapshot.measuredAt(urgentInAnyUnit.get()).isBefore(Instant.now().minus(14, ChronoUnit.DAYS))) {
            return new NextStep("Get medical advice today about your " + Wording.markerInSentence(urgentInAnyUnit.get().name()),
                    "Your latest reading, " + Wording.amount(urgentInAnyUnit.get()) + ", is far outside the reference range whichever unit it has. "
                            + "If the number is right, contact a doctor or urgent care today. If you feel unwell, call emergency services.",
                    "summary", "Prepare summary");
        }
        // could be anything, even urgent, and takes seconds to fix
        Optional<FlaggedValue> noUnit = snapshot.notCompared().stream().filter(LabRanges::needsUnit).findFirst();
        if (noUnit.isPresent()) {
            return new NextStep("Check your " + Wording.markerInSentence(noUnit.get().name()) + " entry",
                    "Your latest reading, " + noUnit.get().value() + ", could not be compared with a range. " + noUnit.get().note()
                            + " Enter it again to see what it means.",
                    "blood", "Enter it again");
        }
        if (urgent.isPresent()) {
            // "today" is wrong for an old reading, but it may never have been followed up
            return new NextStep("Follow up on your " + Wording.markerInSentence(urgent.get().name()),
                    "Your last reading, " + Wording.amount(urgent.get()) + " (" + Wording.ago(snapshot.measuredAt(urgent.get()))
                            + "), was far outside the reference range. If nobody has looked at it since, contact a doctor now. "
                            + "If it was measured again, add the new result.",
                    "blood", "Add new result");
        }
        if (!snapshot.outside().isEmpty()) {
            FlaggedValue first = snapshot.outside().getFirst();
            int others = snapshot.outside().size() - 1;
            String more = others == 0 ? "" : others == 1 ? " One more value is also outside its range."
                    : " " + others + " more values are also outside their range.";
            return new NextStep("Ask a clinician about your " + Wording.markerInSentence(first.name()),
                    "Your latest reading (" + Wording.ago(snapshot.measuredAt(first)) + ") was " + Wording.amount(first) + ", " + Wording.direction(first) + "." + more
                            + " Bring a summary to the appointment.",
                    "summary", "Prepare summary");
        }
        if (snapshot.waterProblem().isPresent()) {
            return new NextStep("Test your water again",
                    snapshot.waterProblem().get().explanation(), "water", "New water check");
        }
        if (snapshot.reports().isEmpty()) {
            return new NextStep("Add your latest blood report",
                    "Type a few values or photograph the page to see how they compare with general ranges.",
                    "blood", "Add blood values");
        }
        if (!snapshot.notCompared().isEmpty()) {
            String names = snapshot.notCompared().stream().limit(4).map(value -> Wording.markerInSentence(value.name()))
                    .collect(Collectors.joining(", "));
            return new NextStep("Ask about the values we can't check",
                    "Everything that could be compared is within a general range. HealthOS could not compare: " + names
                            + ". Bring a summary to your next appointment.",
                    "summary", "Prepare summary");
        }
        return new NextStep("Nothing needs attention right now",
                "Nothing in your log is outside a general range. Keep logging to spot changes early.",
                "history", "See your history");
    }
}
