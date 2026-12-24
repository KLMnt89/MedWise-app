package com.healthos.healthos.service;

import com.healthos.healthos.dto.FlaggedValue;
import com.healthos.healthos.dto.LabValue;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * General adult reference ranges, per unit. Limits are inclusive. A published "below 100" is written as
 * {@code below(..., 100)}, shown as 99, and anything under 100 is in range.
 *
 * <p>Checked in December 2026 against: glucose and A1c, ADA Standards of Care (prediabetes starts at 5.6 mmol/L and
 * 5.7%); lipids, NCEP ATP III; hemoglobin, creatinine, TSH, sodium and potassium, NBME and ACP tables; vitamin D,
 * NIH ODS. Urgent limits are within the range of published hospital critical-value lists, which differ between
 * labs, on the cautious side. This is not a clinical sign-off.
 *
 * <p>A value typed without a unit is judged against every unit it could plausibly be in. If those
 * readings disagree (glucose 25 is very high in mmol/L and very low in mg/dL) the value is reported
 * as "unknown" and the user is asked for the unit, because guessing could invert the result.
 */
@Component
public class LabRanges {

    /** {@code low}/{@code high} may be null when only one side matters. min/max bound believable values.
     *  At or beyond urgentLow or urgentHigh the user is told to get advice today; null means no such limit. */
    private record UnitRange(String unit, Double low, Double high, double min, double max,
                             Double urgentLow, Double urgentHigh, Double below) {

        UnitRange(String unit, Double low, Double high, double min, double max) {
            this(unit, low, high, min, max, null, null, null);
        }

        UnitRange(String unit, Double low, Double high, double min, double max, Double urgentLow, Double urgentHigh) {
            this(unit, low, high, min, max, urgentLow, urgentHigh, null);
        }

        /** The published limit is "below", and {@code high} the last value people usually see under it. */
        UnitRange below(double limit) {
            return new UnitRange(unit, low, high, min, max, urgentLow, urgentHigh, limit);
        }

        boolean urgent(double value) {
            return (urgentLow != null && value <= urgentLow) || (urgentHigh != null && value >= urgentHigh);
        }

        String judge(double value) {
            if (low != null && value < low) {
                return "low";
            }
            return (below != null ? value >= below : high != null && value > high) ? "high" : "normal";
        }

        boolean urgent(LabValue entry) {
            return urgent(entry.value()) && !"unknown".equals(judge(entry));
        }

        /** "<5" is only somewhere below 5: a verdict when all of that is on one side, otherwise "unknown". */
        String judge(LabValue entry) {
            double value = entry.value();
            return switch (entry.sign()) {
                case "<" -> low != null && low > 0 ? (value <= low ? "low" : "unknown") // nothing is below a range that starts at 0
                        : high != null && value <= high ? "normal" : "unknown";
                case ">" -> high != null ? (value >= high ? "high" : "unknown") : value >= low ? "normal" : "unknown";
                default -> judge(value);
            };
        }

        boolean believable(double value) {
            return value >= min && value <= max;
        }

        String window() {
            if (low == null) {
                return "up to " + format(high) + " " + unit;
            }
            if (high == null) {
                return "at least " + format(low) + " " + unit;
            }
            return format(low) + "–" + format(high) + " " + unit;
        }
    }

    private record Marker(String context, List<String> names, List<UnitRange> ranges) {
    }

    /** Different measurements that merely contain the name of a marker we know. */
    private static final Pattern NOT_THE_SAME_TEST = Pattern.compile(
            "\\bratio\\b|e?gfr|filtration|kinase|\\burin|stool|saliva|sweat|fluid|24[ -]?h|excretion|clearance|corpuscular|mean cell|non[ -]?hdl|vldl|particle|oxidized"
                    + "|\\bfree |/|bicarbonate|receptor|antibod|1[,. ]25|dihydroxy|meth(a)?emo|carboxy|oxyh(a)?emo|\\baverage| a2|fetal"
                    + "|reticulocyte|phosphate|csf");

    /** "Hemoglobin F", "hemoglobin S" and so on: a share of all hemoglobin, in percent. */
    private static final Pattern HEMOGLOBIN_VARIANT = Pattern.compile("(h(a)?emoglobin|\\bhb|\\bhgb),? ([acefhs]|bart\\w*|variant\\w*|electro\\w*)$");

    private static final Pattern SAYS_NOT_FASTING = Pattern.compile("\\b(non[- ]?|not )fast");
    private static final Pattern SAYS_FASTING = Pattern.compile("\\bfast(ing|ed)?\\b"); // "8 hr fast", "after overnight fast"
    private static final Pattern NOT_FASTING = Pattern.compile(
            "\\b(\\d{1,3} ?-?(h|hr|hrs|hours?|min|mins|minutes?)|random|casual|post\\w*|after|pp|ppbs|ppbg|rbs|rbg|tolerance|ogtt)\\b");
    /** Its own test: food raises glucose, so it must not be held to, or replace, the fasting result. */
    private static final Marker GLUCOSE_NOT_FASTING = new Marker("not fasting, general adult", List.of("glucose not fasting"), List.of(
            new UnitRange("mmol/L", 3.9, 7.7, 1, 40, 3.0, 16.7).below(7.8),
            new UnitRange("mg/dL", 70.0, 139.0, 20, 900, 54.0, 300.0).below(140)));

    // "=hb" must be a whole word, "==k" the whole name (there is a vitamin K).
    // Order matters: "hemoglobin a1c" must be found before "hemoglobin", "ldl cholesterol" before "cholesterol".
    private static final List<Marker> MARKERS = List.of(
            new Marker("general adult", List.of("a1c", "glycated h", "glycosylated h", "glycohem", "glycohaem"), List.of(
                    new UnitRange("%", 4.0, 5.6, 3, 20).below(5.7),
                    new UnitRange("mmol/mol", 20.0, 38.0, 15, 180).below(39))),
            new Marker("fasting, general adult", List.of("glucose", "blood sugar", "sugar", "=fbs", "=fbg", "=fpg", "=rbs", "=rbg", "=ppbs", "=ppbg", "=glu", "=gluc", "=bsl"), List.of(
                    new UnitRange("mmol/L", 3.9, 5.5, 1, 40, 3.0, 16.7).below(5.6),
                    new UnitRange("mg/dL", 70.0, 99.0, 20, 900, 54.0, 300.0).below(100))),
            new Marker("general adult", List.of("hemoglobin", "haemoglobin", "hgb", "=hb"), List.of(
                    new UnitRange("g/dL", 12.0, 17.0, 3, 25, 7.0, null),
                    new UnitRange("g/L", 120.0, 170.0, 30, 250, 70.0, null))),
            new Marker("general adult", List.of("ldl"), List.of(
                    new UnitRange("mmol/L", null, 3.3, 0.3, 20).below(3.4),
                    new UnitRange("mg/dL", null, 129.0, 10, 800).below(130))),
            new Marker("general adult", List.of("hdl"), List.of(
                    new UnitRange("mmol/L", 1.0, null, 0.2, 5),
                    new UnitRange("mg/dL", 40.0, null, 8, 200))),
            new Marker("general adult", List.of("triglyceride", "=tg", "=trig", "=trigs"), List.of(
                    new UnitRange("mmol/L", null, 1.6, 0.2, 60).below(1.7),
                    new UnitRange("mg/dL", null, 149.0, 20, 5000).below(150))),
            new Marker("general adult", List.of("cholesterol", "=chol"), List.of(
                    new UnitRange("mmol/L", null, 5.1, 1, 25).below(5.2),
                    new UnitRange("mg/dL", null, 199.0, 40, 1000).below(200))),
            new Marker("general adult", List.of("creatinine", "=creat", "=crea"), List.of(
                    new UnitRange("mg/dL", 0.6, 1.3, 0.1, 25),
                    new UnitRange("µmol/L", 53.0, 115.0, 10, 2200))),
            new Marker("general adult", List.of("tsh"), List.of(
                    new UnitRange("mIU/L", 0.4, 4.0, 0, 200))),
            new Marker("general adult", List.of("vitamin d", "vit d", "vit. d", "25-oh", "25oh"), List.of(
                    new UnitRange("nmol/L", 50.0, 125.0, 5, 400),
                    new UnitRange("ng/mL", 20.0, 50.0, 3, 160))),
            new Marker("general adult", List.of("potassium", "==k"), List.of(
                    new UnitRange("mmol/L", 3.5, 5.1, 1, 10, 2.8, 6.0))),
            new Marker("general adult", List.of("sodium", "==na"), List.of(
                    new UnitRange("mmol/L", 135.0, 145.0, 90, 200, 125.0, 155.0)))
    );

    /** What an AI may put in "value": an optional sign, the number, and sometimes the unit. */
    private static final Pattern READING = Pattern.compile(
            "\\s*(<=?|>=?|[≤≥~≈+]?)\\s*(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d{1,3}(?:\\.\\d{3})+,\\d+|\\d{1,3}(?:\\.\\d{3}){2,}|\\d+(?:[.,]\\d+)?)\\s*((?![.,]|\\s*[/–:^*-]\\s*\\d)\\D.*)?");
    /** "1:320", "10^5" and "3+" are results, but not the number they start with. "6.8+" is a number with a flag. */
    private static final Pattern NOT_ONE_NUMBER = Pattern.compile("\\D*\\d+\\s*[:^]\\s*\\d.*|\\D*\\d+\\*\\d+\\s*|\\s*[1-4]\\+.*");
    /** What a lab prints around a number: "(H)", "[3.5-5.1]", "H", "low", "*". The L in "mmol/L" and the * in "10*3/uL" are not flags. */
    private static final Pattern LAB_FLAGS = Pattern.compile("[(\\[][^)\\]]*[)\\]]|[*!↑↓]+(?!\\d)|(?<!\\d)[*!↑↓]+"
            + "|(?<![A-Za-z/µμ%])(hh?|ll?|high|low|crit(ical)?|abnormal)(?![\\w/])", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOT_AND_THREE_DIGITS = Pattern.compile("[1-9]\\d{0,2}\\.\\d{3}");
    private static final Pattern COMMA_AND_THREE_DIGITS = Pattern.compile("[1-9]\\d{0,2},\\d{3}");

    public FlaggedValue judge(LabValue entry) {
        String value = entry.sign() + format(entry.value());
        Optional<Marker> found = find(entry.name());
        if (found.isEmpty()) {
            return unknown(entry, "HealthOS has no reference range for this marker.");
        }
        Marker marker = found.get();

        if (entry.unit() != null && !entry.unit().isBlank()) {
            String wanted = normalizeUnit(entry.unit());
            return marker.ranges().stream()
                    .filter(range -> normalizeUnit(range.unit()).equals(wanted))
                    .findFirst()
                    // not believable and not an emergency: most likely "1.250" meant as 1250, or g/L typed as g/dL
                    .map(range -> {
                        if (!entry.sign().isEmpty() || range.believable(entry.value())) {
                            return result(entry, value, marker, range, false);
                        }
                        // hemoglobin 14 "g/L" is a healthy 14 g/dL with the wrong unit, not an emergency
                        Optional<UnitRange> meant = marker.ranges().stream()
                                .filter(other -> other != range && other.believable(entry.value()) && "normal".equals(other.judge(entry.value()))).findFirst();
                        if (meant.isPresent() || !range.urgent(entry)) {
                            return unknown(entry, "This number does not look right for this marker in " + range.unit() + ". Check it"
                                    + meant.map(other -> ": is the unit " + other.unit() + "?").orElse("."));
                        }
                        FlaggedValue read = result(entry, value, marker, range, false);
                        return new FlaggedValue(read.name(), read.value(), read.status(), "Check the number and the unit first: this is an unusual result. " + read.note(),
                                read.unit(), read.low(), read.high(), read.urgent());
                    })
                    .orElseGet(() -> unknown(entry, "HealthOS has no range for this marker in " + entry.unit().trim() + "."));
        }

        List<UnitRange> plausible = marker.ranges().stream().filter(range -> range.believable(entry.value())).toList();
        if (plausible.isEmpty()) {
            return unknown(entry, "This number does not look right for this marker. Check it and add the unit.");
        }
        if (plausible.stream().map(range -> range.judge(entry)).distinct().count() > 1) {
            String units = String.join(" or ", plausible.stream().map(UnitRange::unit).toList());
            if (plausible.stream().allMatch(range -> range.urgent(entry))) {
                // glucose 25 is dangerously high in mmol/L and dangerously low in mg/dL
                return new FlaggedValue(entry.name(), value, "unknown", "This is far outside the range in " + units
                        + ". Contact a doctor or urgent care today, or call emergency services if you feel unwell. Add the unit to see which it is.",
                        null, null, null, true);
            }
            return unknown(entry, "Add the unit (" + units + "). The answer depends on it.");
        }
        return result(entry, value, marker, plausible.getFirst(), marker.ranges().size() > 1);
    }

    /**
     * Cleans up a value the AI read from a report: a plain number, with the unit in its own field. The status is
     * worked out from the range printed on the report. Our critical limits always apply, so an urgent number is
     * never presented as routine.
     */
    public FlaggedValue fromReport(FlaggedValue read) {
        if (NOT_ONE_NUMBER.matcher(read.value()).matches()) {
            return notNormal(read, "This result is not a single number, so it was not compared.");
        }
        Matcher parts = READING.matcher(withoutFlags(read.value()));
        if (!parts.matches()) {
            // "negative" is an answer; "6..5" is a number we could not read
            return read.value().chars().anyMatch(Character::isDigit) ? notNormal(read, "This number could not be read. Check the report.") : read;
        }
        String unit = unitOrNull(read.unit());
        if (unit == null) {
            unit = unitOrNull(parts.group(3));
        }
        Double number = number(parts.group(2), read.name(), unit);
        if (number == null || DOT_AND_THREE_DIGITS.matcher(parts.group(2)).matches()) {
            Double fits = closestToRange(parts.group(2).replace('.', ','), read.low(), read.high());
            number = fits != null ? fits : number;
        }
        if (number == null) {
            return notNormal(read, "This number can be read in two ways. Check the report.");
        }
        String sign = switch (parts.group(1)) {
            case "<", "<=", "≤" -> "<";
            case ">", ">=", "≥" -> ">";
            default -> "";
        };
        String value = sign + format(number);
        LabValue entry = new LabValue(read.name(), number, unit, sign);
        FlaggedValue judged = judge(entry);
        if (judged.needsAdviceToday()) {
            if (rangeOfAnotherTest(entry, read.low(), read.high(), judged)) {
                return new FlaggedValue(read.name(), value, "unknown", "The range on the report is not one for blood, so this was not compared. "
                        + "Check what was tested: if it was blood, get medical advice today.", unit, read.low(), read.high(), false);
            }
            return new FlaggedValue(read.name(), value, judged.status(), judged.note(), judged.unit(), judged.low(), judged.high(), true);
        }
        unit = canonicalUnit(read.name(), unit);
        Double low = read.low();
        Double high = read.high();
        boolean printedRange = (low != null || high != null) && (low == null || high == null || low < high);
        String status = printedRange
                ? new UnitRange(unit, low, high, 0, 0).judge(entry)
                : judged.status();
        boolean outside = "high".equals(status) || "low".equals(status);
        // "unknown" means the AI could not read it clearly, and a lab's own H or L may rest on a range it did not return
        boolean replaces = !status.equals(read.status())
                && (outside && (printedRange || !read.outsideRange())
                || printedRange && "normal".equals(status) && read.outsideRange());
        if (!replaces && "unknown".equals(status)) {
            return notNormal(new FlaggedValue(read.name(), value, read.status(), read.note(), unit, low, high, read.urgent()),
                    printedRange ? "This does not show whether the value is inside the range on the report." : judged.note());
        }
        if (!replaces) {
            return new FlaggedValue(read.name(), value, read.status(), read.note(), unit, low, high, read.urgent());
        }
        if (!printedRange) {
            return new FlaggedValue(read.name(), value, status, judged.note(), judged.unit(), judged.low(), judged.high(), false);
        }
        String note = ("high".equals(status) ? "Above" : "low".equals(status) ? "Below" : "Within") + " the range on the report ("
                + new UnitRange(unit == null ? "" : unit, low, high, 0, 0).window().trim() + ").";
        return new FlaggedValue(read.name(), value, status, note, unit, low, high, false);
    }

    /** Potassium 45 (25-125) is a normal urine result. A range that is merely misread (3.5-7.1) must not hide an urgent one. */
    private static boolean rangeOfAnotherTest(LabValue entry, Double low, Double high, FlaggedValue judged) {
        if (low == null || high == null || low >= high || judged.low() == null || judged.high() == null
                || !"normal".equals(new UnitRange(entry.unit(), low, high, 0, 0).judge(entry))) {
            return false;
        }
        return high < judged.low() || low > judged.high() || high - low >= 3 * (judged.high() - judged.low());
    }

    /** An AI's "normal" is only kept when a number and a range prove it. */
    private static FlaggedValue notNormal(FlaggedValue read, String reason) {
        return !"normal".equals(read.status()) ? read
                : new FlaggedValue(read.name(), read.value(), "unknown", reason, read.unit(), read.low(), read.high(), read.urgent());
    }

    /** "16,500" is 16500 or 16.5. With 4000–11000 printed next to it only one of them is possible. */
    private static Double closestToRange(String digits, Double low, Double high) {
        double limit = high != null ? high : low != null ? low : 0;
        if (limit <= 0) {
            return null;
        }
        double grouped = Double.parseDouble(digits.replace(",", ""));
        double decimal = Double.parseDouble(digits.replace(',', '.'));
        return Math.abs(Math.log10(grouped / limit)) < 1 ? Double.valueOf(grouped)
                : Math.abs(Math.log10(decimal / limit)) < 1 ? Double.valueOf(decimal) : null;
    }

    static boolean sameUnit(String one, String other) {
        return one != null && other != null && normalizeUnit(one).equals(normalizeUnit(other));
    }

    private static String withoutFlags(String text) {
        return LAB_FLAGS.matcher(text.replaceAll("\\s*/\\s*", "/")).replaceAll(" ").trim();
    }

    private static String unitOrNull(String text) {
        String clean = text == null ? "" : withoutFlags(text);
        return clean.chars().anyMatch(c -> Character.isLetter(c) || c == '%') ? clean : null;
    }

    /** One spelling per unit ("mg/dl" becomes "mg/dL"), so readings from different reports share a chart. */
    private static String canonicalUnit(String name, String unit) {
        return unit == null ? null : find(name).stream().flatMap(marker -> marker.ranges().stream()).map(UnitRange::unit)
                .filter(known -> normalizeUnit(known).equals(normalizeUnit(unit))).findFirst().orElse(unit);
    }

    /** "6,8", "1,200.5" and "1.200,5" are clear. "2,345" is not: the marker decides, or null when it cannot. */
    private static Double number(String digits, String name, String unit) {
        if (digits.indexOf('.') != digits.lastIndexOf('.') || digits.indexOf('.') >= 0 && digits.indexOf(',') > digits.indexOf('.')) {
            return Double.parseDouble(digits.replace(".", "").replace(',', '.')); // "4.500.000" or "1.250,5"
        }
        double grouped = Double.parseDouble(digits.replace(",", ""));
        if (DOT_AND_THREE_DIGITS.matcher(digits).matches()) {
            // TSH "2.345" is a decimal, triglycerides "1.250" mg/dL can only be 1250
            List<UnitRange> known = ranges(name, unit);
            return known.stream().noneMatch(range -> range.believable(grouped)) && known.stream().anyMatch(range -> range.believable(grouped * 1000))
                    ? grouped * 1000 : grouped;
        }
        if (digits.indexOf('.') >= 0 || digits.indexOf(',') != digits.lastIndexOf(',')) {
            return grouped;
        }
        double decimal = Double.parseDouble(digits.replace(',', '.'));
        if (!COMMA_AND_THREE_DIGITS.matcher(digits).matches()) {
            return decimal;
        }
        List<UnitRange> ranges = ranges(name, unit);
        if (ranges.stream().anyMatch(range -> range.believable(decimal))) {
            return ranges.stream().anyMatch(range -> range.believable(grouped)) ? null : decimal;
        }
        return ranges.stream().anyMatch(range -> grouped >= range.min()) ? grouped : null;
    }

    private static List<UnitRange> ranges(String name, String unit) {
        return find(name).map(Marker::ranges).orElse(List.of()).stream()
                .filter(range -> unit == null || unit.isBlank() || normalizeUnit(range.unit()).equals(normalizeUnit(unit))).toList();
    }

    /** True for a marker we know that was typed without the unit needed to judge it. */
    public static boolean needsUnit(FlaggedValue value) {
        return "unknown".equalsIgnoreCase(value.status()) && (value.unit() == null || value.unit().isBlank())
                && value.value() != null && value.value().matches("\\s*[<>]?[\\d.,]+\\s*") // "negative" has no unit
                && value.name() != null && find(value.name()).isPresent();
    }

    /** A long history asks for the same few names thousands of times. */
    private static final Map<String, String> KEYS = new ConcurrentHashMap<>();

    /** One identity for every spelling of a marker. */
    public static String key(String name) {
        if (name == null) {
            return "";
        }
        String known = KEYS.get(name);
        if (known == null) {
            known = find(name).map(marker -> marker.names().getFirst())
                    .orElseGet(() -> name.toLowerCase(Locale.ROOT)).replaceAll("[^\\p{L}\\p{N}]", "");
            if (KEYS.size() >= 5000) {
                KEYS.clear(); // names come from users, so this must not grow forever
            }
            KEYS.put(name, known);
        }
        return known;
    }

    private static FlaggedValue result(LabValue entry, String value, Marker marker, UnitRange range, boolean assumed) {
        String status = range.judge(entry);
        if ("unknown".equals(status)) {
            return unknown(entry, "\"" + value + "\" does not show whether this is inside the range (" + marker.context() + ": " + range.window() + ").");
        }
        String note = switch (status) {
            case "high" -> "Above the reference range";
            case "low" -> "Below the reference range";
            default -> "Within the reference range";
        };
        note += " (" + marker.context() + ": " + range.window() + ").";
        if ("normal".equals(status)) {
            if (range.high() != null && entry.value() > range.high()) {
                note += " Anything below " + format(range.below()) + " " + range.unit() + " is in range.";
            }
            note += differsBySex(marker, range, entry.value());
        }
        boolean urgent = range.urgent(entry);
        if (urgent) {
            note += " This is far outside the range. Contact a doctor or urgent care today, or call emergency services if you feel unwell.";
        }
        if (assumed) {
            note += " No unit was given, so " + range.unit() + " was assumed.";
        }
        return new FlaggedValue(entry.name(), value, status, note, range.unit(), range.low(), range.high(), urgent);
    }

    /** The app does not ask for sex, so a value that is only normal for one must not be called plainly normal. */
    private static String differsBySex(Marker marker, UnitRange range, double value) {
        return switch (marker.names().getFirst()) {
            case "hemoglobin" -> {
                double gramsPerDl = "g/L".equals(range.unit()) ? value / 10 : value;
                yield gramsPerDl < 13.5 ? " This can be low for a man: many labs start at 13.5 g/dL (135 g/L) for men."
                        : gramsPerDl > 16 ? " This can be high for a woman: many labs stop at 16 g/dL (160 g/L) for women." : "";
            }
            case "hdl" -> value < ("mg/dL".equals(range.unit()) ? 50 : 1.3)
                    ? " This is low for a woman, where 1.3 mmol/L (50 mg/dL) or more is advised." : "";
            default -> "";
        };
    }

    private static FlaggedValue unknown(LabValue entry, String note) {
        return new FlaggedValue(entry.name(), entry.sign() + format(entry.value()), "unknown", note, entry.unit(), null, null, false);
    }

    private static Optional<Marker> find(String rawName) {
        String name = rawName.toLowerCase(Locale.ROOT).replace('_', ' ').replace("ä", "ae").trim();
        if (NOT_THE_SAME_TEST.matcher(name).find()) {
            return Optional.empty();
        }
        if (HEMOGLOBIN_VARIANT.matcher(name).find()) {
            return Optional.empty();
        }
        Optional<Marker> found = MARKERS.stream().filter(marker -> marker.names().stream().anyMatch(known -> matches(name, known))).findFirst();
        boolean notFasting = SAYS_NOT_FASTING.matcher(name).find() || !SAYS_FASTING.matcher(name).find() && NOT_FASTING.matcher(name).find();
        return found.map(marker -> notFasting && "glucose".equals(marker.names().getFirst()) ? GLUCOSE_NOT_FASTING : marker);
    }

    private static boolean matches(String name, String known) {
        if (known.startsWith("==")) {
            return name.replaceFirst("^(serum|plasma|blood|s\\.?) ", "").replaceFirst("\\+$", "").equals(known.substring(2));
        }
        return known.startsWith("=")
                ? List.of(name.split("[^\\p{L}\\p{N}]+")).contains(known.substring(1))
                : name.contains(known);
    }

    private static String normalizeUnit(String unit) {
        String clean = unit.toLowerCase(Locale.ROOT).replace('µ', 'u').replace('μ', 'u').replace(" ", "")
                .replaceFirst("^(m?)gms?/", "$1g/").replaceFirst("^(m?)g(%|/100ml)$", "$1g/dl");
        return switch (clean) {
            case "ug/l", "mcg/l" -> "ng/ml";
            case "uiu/ml", "mu/l", "uu/ml" -> "miu/l";
            case "mcmol/l" -> "umol/l";
            case "meq/l" -> "mmol/l"; // identical for sodium and potassium, the only markers reported this way
            default -> clean;
        };
    }

    static String format(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
