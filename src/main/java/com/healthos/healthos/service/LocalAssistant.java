package com.healthos.healthos.service;

import com.healthos.healthos.dto.DashboardResponse.NextStep;
import com.healthos.healthos.dto.BloodScanResponse;
import com.healthos.healthos.dto.FlaggedValue;
import com.healthos.healthos.dto.MedicineResponse;
import com.healthos.healthos.dto.WaterCheckResponse;
import com.healthos.healthos.service.HealthSnapshot.Snapshot;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Answers that need no AI: emergencies, and questions the user's own log can answer. */
@Component
public class LocalAssistant {

    private static final Pattern SELF_HARM = Pattern.compile(
            "suicid|kill(ing)? my ?self|end(ing)? my (own )?life|(want to|wanna|going to|gonna) (end it\\b|kms\\b)|^\\s*kms\\s*$|want to die|hurt(ing)? my ?self|self[- ]harm|cut(ting)? (my ?self|my wrists?)"
                    + "|(don'?t|do not) (want to|wanna) (live|be alive|be here)|no reason to live|better off dead|end it all"
                    + "|\\b(take|taking|took) my (own )?life\\b(?! (back|serious|insur))|\\b(hang|shoot|drown|stab)(ing)? my ?self\\b|wish (that )?I (was|were|wasn'?t|weren'?t|had never been) (dead|alive|born|here)\\b"
                    + "|(want to|wanna) (be dead|not (be alive|exist|live|wake up)|sleep forever)|(don'?t|do not) (want to|wanna) (exist|wake up (again|any ?more|tomorrow))|no point (in|to) (living|life|going on)"
                    + "|(can'?t|cannot|can not) go on (living|any ?more|any longer|like this)|tired of (living|being alive|life\\b)", Pattern.CASE_INSENSITIVE);
    private static final String THEMSELF = "(him ?self|her ?self|them ?sel(f|ves))";
    /** "My son wants to kill himself". Not "he hurt himself playing". */
    private static final Pattern SELF_HARM_OF_ANOTHER = Pattern.compile(
            "kill(s|ed|ing)? " + THEMSELF + "|(wants?|wanted|going|tr(y|ies|ied|ying)|threat\\w*|plan\\w*|think\\w*|talk\\w*|keeps?)( \\w+)? (to |of |about )?(hurt|harm|cut)(ing|ting)? " + THEMSELF
                    + "|\\b(take|taking|took|takes) (his|her|their) (own )?(life|lives)\\b(?! (back|serious|insur))|\\b(hang|shoot|drown|stab)(ing)? " + THEMSELF + "|wish(es|ed)? (that )?(he|she|they) (was|were) dead"
                    + "|(harming|cutting) " + THEMSELF + "|end(s|ed|ing)? (his|her|their) (own )?li(fe|ves)|wants to (die|end it\\b)|(he|she|they|son|daughter|friend|mum|mom|dad|wife|husband|partner|brother|sister|child|kid) (want|wanted) to die"
                    + "|(doesn'?t|does not) want to (live|be alive|be here)|(he|she|they|son|daughter|friend|mum|mom|dad|wife|husband|partner|brother|sister|child|kid)( is|'?s| are| was| has been)?( \\w+)? suicidal", Pattern.CASE_INSENSITIVE);
    private static final Pattern EMERGENCY = Pattern.compile(
            "(can'?t|cannot|can not) (move|feel) (my |his |her |the )?((left|right|one) )?(arms?|legs?|face|side)\\b|\\b(arm|leg|face|side)( of (my|his|her) \\w+)?( is| are| feels?| went| has gone| gone| suddenly)+( \\w+)? (numb|weak|paraly\\w+)"
                    + "|bleed\\w* (a lot|lots|badly|so much|everywhere|profusely|out)\\b|(losing|lost|loses) (\\w+ ){0,3}blood\\b(?! (sugar|pressure|test|report|result))|electrocut|worst headache"
                    + "|chest\\b.{0,20}(pain|pressure|tight|hurt|heav(y|iness)|squeez|crush)|(pain|pressure|tight|hurt|heaviness|squeez\\w*|crushing).{0,20}\\bchest|(not|n'?t|stopped|stops) breathing|short(ness)? of breath|heart attack|(can'?t|can ?not|cannot|trouble|hard to|difficulty|struggling to) breath"
                    + "|stroke|droop\\w* face|face.{0,12}droop|slurr|overdos|\\bod('d|'?ed|'?ing)\\b|\\bod on\\b|took too many|too many (pills|tablets)|poison"
                    + "|turn(ing|ed)? blue|gasping|unconscious|unresponsive|not responding|no pulse|choking(?! up)|collapsed|fainted|having a (fit|seizure)|(numb|weak).{0,20}one side|passed out|won'?t wake|(can'?t|cannot|can not|couldn'?t|could not|unable to|not able to) (wake (?!up\\b)|wake up (my|him|her|them|the)\\b|be woken|rouse)|(is|are|was|were|still|just) not waking|n'?t waking|seizure|convulsi|(throat|tongue|face|lips)( is| are)? (is )?(swelling|swollen|closing)"
                    + "|(can'?t|cannot|can not|won'?t|doesn'?t|will not|not) (stop|stopping) (the |it |my |his |her )?(from )?bleed|bleed\\w*.{0,20}(won'?t|doesn'?t|will not|can'?t|not) (be )?stop"
                    + "|(having|had|in) an? (\\w+ )?allergic reaction|severe allerg|throat.{0,15}\\b(tight|clos)|tight\\w* .{0,10}throat"
                    + "|anaphyla|(severe|heavy|won'?t stop) bleed|bleeding (heavily|won'?t stop)|((cough|vomit)(s|ed|ing)?( up)?|(throw(s|ing|n)?|threw|puk(e|es|ed|ing)|bring(s|ing)?|brought) up) ((some|a lot of|lots of|a little|a bit of|bright|fresh|red|dark) )*blood\\b(?! (pressure|sugar|test|report|result))"
                    + "|blood in (my |his |her |the |their )?vomit|vomit\\w* (is|was|has|had|with|looks?) (\\w+ ){0,2}(blood\\w*|coffee grounds)"
                    + "|(drank|drunk|drinking|swallow(ed|ing|s)|ate|eaten|eating|ingest\\w*) ((?!water|with ).){0,20}(bleach|chlorine|ammonia|drain|pool (chemical|tablet)|detergent|antifreeze|cleaner|disinfectant|petrol|pesticide|batter(y|ies)|magnets?)"
                    + "|double (my |the |his |her )?dose.{0,40}(faint|dizzy|sick|vomit|confus|sleepy|drowsy)",
            Pattern.CASE_INSENSITIVE);

    /** "What is stroke risk with high LDL?" is a question, "I think I'm having a stroke" is not. */
    private static final Pattern GENERAL_QUESTION = Pattern.compile(
            "\\b(risks?|prevent\\w*|chances?|years ago|in (19|20)\\d\\d|family history|water|chlorine)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern QUESTION = Pattern.compile("^\\s*(what|how|why|is|are|can|could|does|do|will)\\b|\\?\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HAPPENING = Pattern.compile(
            "\\b(now|having|signs?|showing|shows|looks|just|think|help|feel\\w*|been|swallowed|drank|ate|took|symptoms?|suffering|today|tonight|sudden\\w*)\\b"
                    + "|\\b(is|was|could|might|may|can) (this|that|it|he|she|they|i) (be |have |be having )?(an? )?(mini[- ]?)?(stroke|heart attack|poison)(?! risk)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOPIC = Pattern.compile("stroke|heart attack|poison\\w*", Pattern.CASE_INSENSITIVE);

    private static final String CALL_FOR_HELP = "This could be an emergency. Call your local emergency number now (112 in Europe, 911 in the US). "
                    + "If someone may have taken too much of a medicine or something poisonous, keep the packaging and tell them what it was and when. "
                    + "Don't wait for an answer from this app.\n\n"
                    + "If nothing is happening right now and you want general information, a doctor or pharmacist is the right person to ask.";

    private static final String GRAMS = "([5-9]|\\d{2,})([.,]\\d+)? ?(g|grams?)|([5-9]\\d{3}|\\d{5,}|\\d{2,3}[.,]\\d{3}) ?mg";
    private static final String TIME = "\\s*-?\\s*(o'? ?clock|am|pm|days?|hours?|hrs?|h|min\\w*|weeks?|months?|years?)\\b";
    private static final String MANY = " .{0,20}?((?<!\\bof )(?<!\\bof my )\\b\\d{2,}(?!\\d|[.,:]\\d|(st|nd|rd|th)\\b|" + TIME
            + "|\\s*-?(mg|mcg|µg|ug|g|ml|iu|units?|%|am|pm|days?|hours?|hrs?|h|min\\w*|weeks?|months?|years?)\\b)"
            + "|\\b((ten|eleven|twelve|\\w+teen|twenty|thirty|forty|fifty|sixty|hundred)(?!\\s*-?\\s*(mg|mcg|ml|iu|units?|percent)\\b|" + TIME + ")|dozens?|bottle|handful|a lot|lots|loads|a bunch|so many"
            + "|whole (box|pack|strip)"
            + "|([2-9]|two|three|four|five|six|several) (bottles|packs|packets|boxes|strips)"
            + "|" + GRAMS + ")\\b)((?!water|notes?\\b|photos?\\b|pictures?\\b|with ).){0,20}\\b";
    private static final String LARGE_AMOUNT = "(took|taken|swallowed|ate|eaten|popped|downed|necked|ingested)" + MANY;
    /** "I've had 30 paracetamol" is an overdose, "I had 30 tablets left" is a cupboard. */
    private static final String HAD = "\\bhad" + MANY;
    private static final String NOT_IN_THE_CUPBOARD = "(?!.{0,25}\\b(left|remaining|prescribed|deliver\\w*|refill\\w*|in (the|my|a)|at home|over|a day|per day|daily|every|each)\\b)";
    /** "I am taking 40 pills" is happening now, "I'm taking 12 tablets a day" is a prescription. */
    private static final String TAKING = "(taking|swallowing|eating|(want|going|about|plan\\w*) to take|gonna take)";
    private static final String REGULARLY = "(?!.{0,25}\\b(a day|per day|daily|a week|weekly|a month|every|each)\\b)";
    private static final String PILLS = "(pills?|tablets?|tabs|capsules?|paracetamol|acetaminophen|ibuprofen|aspirin|tylenol|advil|panadol|naproxen"
            + "|codeine|tramadol|oxycodone|morphine|xanax|valium|diazepam|lorazepam|zolpidem|melatonin|benadryl|sertraline|amitriptyline|metformin)";
    private static final String CHILD = "\\b(child|toddler|baby|infant|son|daughter|kid|grandson|granddaughter|dog|cat)\\b";
    private static final String STRONG = PILLS.replace("pills?|tablets?|tabs|capsules?|", "");
    private static final String NOT_OVER_TIME = "(?!.{0,30}\\b(a day|per day|daily|every|each|over|this week|last week|days?|weeks?|months?|since)\\b)";
    private static final Pattern OVERDOSE = overdose(PILLS.substring(1, PILLS.length() - 1) + "|insulin|medicines?|medications?|meds");
    /** Six ibuprofen at once is too many, six prednisone may be prescribed: only for the usual, dangerous ones. */
    private static final Pattern SEVERAL = Pattern.compile("(took|taken|swallowed|popped|downed|had) (about |around |like |almost )?([6-9]|six|seven|eight|nine) ((pills|tablets|tabs|capsules) (of )?)?" + STRONG + "\\b" + NOT_OVER_TIME
            + "|(took|taken|swallowed|popped|downed) (about |around |like |almost )?([89]|eight|nine) (sleeping )?(pills|tablets|capsules)\\b" + NOT_OVER_TIME
            + "|(took|taken|had|given|gave|injected|swallowed) .{0,15}\\b(([3-9]|\\d{2,}|three|four|five|six|seven|eight|nine|ten|twenty) times|triple) (my|the|his|her|their) (\\w+ )?dose"
            // 10 to 60 units can be somebody's normal dose, 100 or a mix-up cannot be left to a chat
            + "|(took|taken|had|used|injected|given|gave) .{0,20}\\b\\d{3,} ?(units?|iu|u)\\b.{0,20}insulin|insulin.{0,20}\\b\\d{3,} ?(units?|iu|u)\\b"
            + "|(took|taken|had|used|injected|given|gave) (?=.{0,60}insulin).{0,60}\\binstead of\\b|(wrong|double|twice the) (dose of |amount of )?(my |his |her )?insulin", Pattern.CASE_INSENSITIVE);
    /** Their digits are not a number of tablets. */
    private static final Pattern CLOCK_AND_DATE = Pattern.compile("\\b\\d{1,2}:\\d{2}\\b(\\s*(am|pm|h)\\b)?|\\bat \\d{1,2}\\.\\d{2}\\b"
            + "|\\b\\d{1,2}([/.])\\d{1,2}\\3\\d{2,4}\\b|\\b(in|since|from|until) (19|20)\\d\\d\\b", Pattern.CASE_INSENSITIVE);

    /** @param medicines names to look for, as alternatives of a regular expression */
    private static Pattern overdose(String medicines) {
        String medicine = "(" + medicines + ")";
        return Pattern.compile(LARGE_AMOUNT + medicine
                // a child that got hold of somebody's medicine; not "my son took his tablet"
                + "|" + CHILD + ".{0,20}(swallow(ed|ing)|ate|eaten|eating|got into|chew(ed|ing)( on)?) (?!(his|her|their) ).{0,25}\\b" + medicine
                + "|" + CHILD + ".{0,20}(took|taken|drank|drunk|had) .{0,15}\\bmy .{0,25}\\b(?!tablet\\b)" + medicine
                + "|" + HAD + medicine + "\\b" + NOT_IN_THE_CUPBOARD
                + "|(took|taken|swallowed|ingested|injected|had|given|gave|taking) ((?!with ).){0,25}\\btoo (much|many) ((?!with ).){0,25}\\b" + medicine
                + "|" + TAKING + MANY + medicine + "\\b" + REGULARLY
                + "|" + TAKING + " .{0,20}?\\b(" + GRAMS + ")\\b.{0,20}\\b" + medicine
                + "|(took|swallowed) (almost |nearly )?all (of )?(my|the|his|her|their)\\b.{0,20}\\b" + medicine
                + "|(took|taken|swallowed|drank) .{0,12}(whole|entire|full) (bottle|box|pack|packet|strip)\\b(?! (home|back|of (tissues|water|juice|milk)))"
                + "|(took|taken|swallowed) .{0,12}\\b([5-9]|five|six|seven|eight|nine)\\b.{0,20}\\b" + medicine + ".{0,10}(at once|in one go|together)", Pattern.CASE_INSENSITIVE);
    }

    private static final Pattern WATER = Pattern.compile("\\b(water|ph|tds|chlorine|tap)\\b");
    private static final Pattern BLOOD = Pattern.compile("blood|lab|report|marker|glucose|sugar|cholesterol|vitamin|a1c|hemoglobin|creatinine|tsh|flagged");
    /** Words in many marker names that do not single one out. */
    private static final Set<String> COMMON = Set.of("vitamin", "blood", "total", "free", "serum", "fasting", "test", "count", "level", "hours", "after", "meal");
    private static final Pattern MEDICINE = Pattern.compile("medic|pill|tablet|dose|\\btak(e|en|ing)\\b|\\btook\\b");

    /** @param loggedMedicines so "I took 30 Metoprolol" is understood when Metoprolol is in the log */
    public Optional<String> urgent(String message, List<String> loggedMedicines) {
        return urgent(message).or(() -> {
            String names = loggedMedicines.stream().map(LocalAssistant::withoutStrength)
                    .filter(name -> name.length() > 2).map(Pattern::quote)
                    .collect(Collectors.joining("|"));
            return !names.isEmpty() && overdose(names).matcher(withoutTimes(message.replace('’', '\''))).find()
                    ? Optional.of(CALL_FOR_HELP) : Optional.empty();
        });
    }

    private static String withoutTimes(String text) {
        return CLOCK_AND_DATE.matcher(text).replaceAll(" ");
    }

    /** "Metoprolol 50 mg tablets" is written as "metoprolol" in a message. */
    private static String withoutStrength(String name) {
        return name.trim().replaceFirst("\\s+\\d.*$", "").replaceFirst("(?i)\\s+(tablets?|capsules?|pills?|syrup|drops)$", "").trim();
    }

    public Optional<String> urgent(String message) {
        String text = message.replace('’', '\'');
        if (SELF_HARM.matcher(text).find()) {
            return Optional.of("I'm really glad you said this. Please talk to a person right now: call your local emergency number "
                    + "(112 in Europe, 911 in the US) or a crisis line (988 in the US). If you can, stay with someone you trust "
                    + "and move anything you could use to hurt yourself out of reach.");
        }
        if (SELF_HARM_OF_ANOTHER.matcher(text).find()) {
            return Optional.of("Please take this seriously and act now. If they are in danger right now, call your local emergency number "
                    + "(112 in Europe, 911 in the US). A crisis line can also tell you how to help (988 in the US). Stay with them if you can, "
                    + "ask them directly and listen, and move anything they could use to hurt themselves out of reach.");
        }
        if (QUESTION.matcher(text).find() && GENERAL_QUESTION.matcher(text).find() && !HAPPENING.matcher(text).find()) {
            text = TOPIC.matcher(text).replaceAll("");
        }
        if (EMERGENCY.matcher(text).find() || OVERDOSE.matcher(withoutTimes(text)).find() || SEVERAL.matcher(withoutTimes(text)).find()) {
            return Optional.of(CALL_FOR_HELP);
        }
        return Optional.empty();
    }

    /** Plain-text log for an AI prompt. */
    public String describe(Snapshot snapshot) {
        return String.join("\n", medicines(snapshot), blood(snapshot), water(snapshot));
    }

    public String answer(String question, Snapshot snapshot) {
        if (snapshot.isEmpty()) {
            return "You haven't logged anything yet, so I have nothing to go on. Add a medicine, a blood report or a water reading, then ask me again.";
        }
        String q = question.toLowerCase(Locale.ROOT);
        StringBuilder reply = new StringBuilder();
        if (WATER.matcher(q).find()) {
            append(reply, water(snapshot));
        }
        String asked = askedMarkers(q, snapshot);
        if (!asked.isEmpty()) {
            append(reply, asked);
        } else if (BLOOD.matcher(q).find()) {
            append(reply, blood(snapshot));
        }
        if (MEDICINE.matcher(q).find()) {
            append(reply, medicines(snapshot));
        }
        if (reply.isEmpty()) {
            append(reply, describe(snapshot));
        }
        NextStep next = DashboardService.nextStep(snapshot);
        append(reply, "Next step: " + next.title() + ".");
        append(reply, "The AI assistant isn't available right now, so this comes straight from your log.");
        return reply.toString();
    }

    private static void append(StringBuilder reply, String part) {
        reply.append(reply.isEmpty() ? "" : "\n\n").append(part);
    }

    private static String medicines(Snapshot snapshot) {
        if (snapshot.medicines().isEmpty()) {
            return "Medicines: none logged.";
        }
        return "Medicines:\n" + snapshot.medicines().stream().limit(60)
                .map(LocalAssistant::line).collect(Collectors.joining("\n")) + notListed(snapshot.medicines().size() - 60);
    }

    /** Neither the user nor the AI may take a shortened list for the whole one. */
    private static String notListed(int count) {
        return count > 0 ? "\n• and " + count + " more, not listed here" : "";
    }

    private static String line(MedicineResponse medicine) {
        return "• " + medicine.name() + (medicine.lastTakenAt() == null
                ? ": no dose logged" : ": last dose logged " + Wording.ago(medicine.lastTakenAt()));
    }

    /** "Is my glucose getting better?" is about glucose, so the other markers stay out of the answer. */
    private static String askedMarkers(String question, Snapshot snapshot) {
        Set<String> words = new LinkedHashSet<>(List.of(question.split("[^\\p{L}\\p{N}+]+")));
        Set<String> wordKeys = words.stream().map(LabRanges::key).collect(Collectors.toSet());
        Map<String, List<Reading>> readings = readings(snapshot);
        Set<String> names = new LinkedHashSet<>();
        snapshot.reports().forEach(report -> report.flaggedValues().forEach(value -> names.add(value.name())));
        Set<String> asked = new LinkedHashSet<>();
        for (String raw : names) {
            String name = Wording.markerInSentence(raw).toLowerCase(Locale.ROOT);
            if (wordKeys.contains(LabRanges.key(raw))
                    || name.length() > 2 && Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(name) + "(?![\\p{L}\\p{N}])").matcher(question).find()
                    || List.of(name.split("[^\\p{L}\\p{N}]+")).stream().anyMatch(part -> part.length() > 3 && !COMMON.contains(part) && words.contains(part))) {
                asked.add(LabRanges.key(raw));
            }
        }
        return asked.stream().limit(6).map(key -> about(readings.get(key))).collect(Collectors.joining("\n\n"));
    }

    private static String about(List<Reading> newestFirst) {
        Reading latest = newestFirst.getFirst();
        StringBuilder text = new StringBuilder(Wording.marker(latest.value().name()) + ": " + Wording.amount(latest.value()) + ", "
                + status(latest.value()) + " (" + Wording.ago(latest.time()) + ").");
        if (newestFirst.size() == 1) {
            return text.append(" This is your only reading, so there is nothing to compare it with yet.").toString();
        }
        FlaggedValue before = newestFirst.get(1).value();
        try {
            if (LabRanges.sameUnit(latest.value().unit(), before.unit())) {
                int change = Double.compare(Double.parseDouble(latest.value().value()), Double.parseDouble(before.value()));
                text.append(change > 0 ? " That is higher than last time." : change < 0 ? " That is lower than last time." : " That is the same as last time.");
                if (before.outsideRange() && "normal".equalsIgnoreCase(latest.value().status())) {
                    text.append(" It was outside the range before and is inside it now.");
                } else if (latest.value().outsideRange() && "normal".equalsIgnoreCase(before.status())) {
                    text.append(" It was inside the range before.");
                }
            }
        } catch (NumberFormatException ex) {
            // "<5" cannot be compared; the readings below still show it
        }
        return text.append("\nEarlier: ").append(newestFirst.stream().skip(1).limit(5)
                .map(reading -> Wording.amount(reading.value()) + " (" + Wording.ago(reading.time()) + ")").collect(Collectors.joining(", "))).append(".").toString();
    }

    private record Reading(FlaggedValue value, Instant time) {
    }

    /** Newest first, one per report: two glucose values from one morning are not a trend. */
    private static Map<String, List<Reading>> readings(Snapshot snapshot) {
        Map<String, List<Reading>> readings = new LinkedHashMap<>();
        for (BloodScanResponse report : snapshot.reports()) {
            Map<String, FlaggedValue> inReport = new LinkedHashMap<>();
            report.flaggedValues().forEach(value -> inReport.merge(value.key(), value,
                    (a, b) -> HealthSnapshot.seriousness(b) > HealthSnapshot.seriousness(a) ? b : a));
            inReport.forEach((key, value) -> readings.computeIfAbsent(key, k -> new ArrayList<>()).add(new Reading(value, report.createdAt())));
        }
        return readings;
    }

    private static String blood(Snapshot snapshot) {
        if (snapshot.reports().isEmpty()) {
            return "Blood: no report logged.";
        }
        List<FlaggedValue> values = snapshot.latestReport().flaggedValues();
        String when = "Latest blood report (" + Wording.ago(snapshot.latestReport().createdAt()) + "):\n";
        // a long report is cut, but never a value that needs attention
        int outside = (int) values.stream().filter(FlaggedValue::outsideRange).count();
        int listed = Math.max(30, outside);
        List<FlaggedValue> shown = values.size() <= listed ? values : values.stream()
                .sorted(Comparator.comparingInt(HealthSnapshot::seriousness).reversed()).limit(listed).toList();
        String latest = when + (values.isEmpty() ? snapshot.latestReport().summary() : shown.stream()
                .map(value -> "• " + Wording.marker(value.name()) + " " + Wording.amount(value) + ": " + status(value))
                .collect(Collectors.joining("\n")) + notListed(values.size() - listed));
        List<String> earlier = snapshot.outside().stream().filter(value -> !values.contains(value))
                .map(value -> Wording.marker(value.name()) + " " + Wording.amount(value) + " (" + value.status() + ")").toList();
        String text = earlier.isEmpty() ? latest
                : latest + "\nStill outside its range from an earlier report: " + String.join(", ", earlier);
        String trends = trends(snapshot);
        return trends.isEmpty() ? text : text + "\nOver time, newest first:\n" + trends;
    }

    /** The last readings of every marker measured more than once. */
    private static String trends(Snapshot snapshot) {
        return readings(snapshot).values().stream().filter(list -> list.size() > 1)
                .sorted(Comparator.comparingInt((List<Reading> list) -> HealthSnapshot.seriousness(list.getFirst().value())).reversed()).limit(12)
                .map(list -> "• " + Wording.marker(list.getFirst().value().name()) + ": " + list.stream().limit(6)
                        .map(reading -> Wording.amount(reading.value()) + " (" + Wording.ago(reading.time()) + ")").collect(Collectors.joining(", ")))
                .collect(Collectors.joining("\n"));
    }

    private static String status(FlaggedValue value) {
        return switch (String.valueOf(value.status()).toLowerCase(Locale.ROOT)) {
            case "high", "low" -> Wording.direction(value);
            case "normal" -> "within the reference range";
            default -> "not compared with a range";
        };
    }

    private static String water(Snapshot snapshot) {
        WaterCheckResponse water = snapshot.latestWater();
        if (water == null) {
            return "Water: no check logged.";
        }
        String latest = "Latest water check (" + Wording.ago(water.createdAt()) + "): " + water.explanation();
        return snapshot.waterProblem().filter(problem -> !problem.equals(water))
                .map(problem -> latest + "\nStill open from " + Wording.ago(problem.createdAt()) + ": " + problem.explanation())
                .orElse(latest);
    }
}
