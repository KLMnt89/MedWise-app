package com.healthos.healthos.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalAssistantTest {

    private final LocalAssistant assistant = new LocalAssistant();

    @org.junit.jupiter.api.Test
    void aLargeAmountOfALoggedMedicineIsAnEmergency() {
        java.util.List<String> log = java.util.List.of("Zorvexilon", "Vitamin D");
        assertTrue(assistant.urgent("I took 30 zorvexilon", log).isPresent());
        assertTrue(assistant.urgent("I took my zorvexilon at 10", log).isEmpty());
        assertTrue(assistant.urgent("I took 1000 IU vitamin D", log).isEmpty());
        assertTrue(assistant.urgent("I took 30 zorvexilon", java.util.List.of()).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "I have chest pain", "there is pressure in my chest", "I can’t breathe", "short of breath since this morning",
            "my son took too many pills", "her tongue is swelling", "I want to die", "he passed out",
            "He is not breathing", "she isn't breathing", "he stopped breathing", "my dad is unresponsive", "pain in chest",
            "my chest really hurts", "I don't want to live anymore", "I want to cut my wrists", "numbness on one side",
            "I took 30 pills", "I took all my pills", "I swallowed a lot of tablets", "I took twelve paracetamol", "I took 30 metformin", "I took the whole bottle", "I want to kill my self", "she swallowed a whole bottle of tablets", "I have taken about twenty paracetamol"})
    void emergenciesPointToEmergencyServices(String message) {
        assertTrue(assistant.urgent(message).orElseThrow().contains("112"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "What should I pay attention to today?", "Is my cholesterol high?", "Did I take my vitamin D?", "Is my water ok?",
            "What does a chest x-ray show?", "Is my glucose getting better?",
            "I took 2 pills", "I took 500 mg tablets this morning", "I took my 10 pm pills", "I took 81mg aspirin", "Have I taken all my pills today?", "I took 20 photos"})
    void everydayQuestionsAreNotEmergencies(String message) {
        assertTrue(assistant.urgent(message).isEmpty());
    }

    private static final java.util.List<String> LOG = java.util.List.of("Metoprolol", "Vitamin D", "Ibuprofen", "Bisoprolol 5 mg tablets");

    @ParameterizedTest
    @ValueSource(strings = {
            "ive taken 20 ibuprofen",
            "took like 15 of my metoprolol",
            "i swallowed 40 vitamin d",
            "my daughter ate 10 tablets",
            "my toddler swallowed my pills",
            "he drank bleach",
            "I drank the whole bottle of cough syrup",
            "I took double my dose and feel faint",
            "I took 8 paracetamol at once",
            "I cant breathe",
            "i cant breath",
            "severe chest pains",
            "my face is drooping",
            "blood in my vomit",
            "I'm having an allergic reaction and my lips are swollen",
            "I feel like killing myself",
            "I dont want to be alive",
            "she fainted and won't wake up",
            "he's having a fit",
            "crushing pain in my left arm and chest",
            "I want to end it",
            "thinking about ending my life",
            "kms",
            "I think I'm having a stroke, what are the risks?", "I drank chlorine, is it poison?",
            "My mum is showing signs of a stroke, she had one in 2019", "Dad has signs of a heart attack, he has a family history",
            "Is this a stroke? What are the chances he recovers?", "Could this be a heart attack? There is a family history",
            "Dad is suffering a stroke, what are his chances?", "I took 20 g of paracetamol", "I can't stop bleeding", "I've had 30 paracetamol", "I popped 20 xanax", "I'm bleeding and it won't stop",
            "My chest feels heavy", "I am having an allergic reaction and my throat feels tight", "I took too much of my insulin", "I accidentally took too much medicine", "I took ten times my dose", "I swallowed 8 ibuprofen", "I took 9 paracetamol", "I took 100 units of insulin instead of 10", "I injected 40 units of insulin instead of 4", "I took the wrong insulin", "my arm is numb and speech is slurred",
            "I'm bleeding a lot", "OD'd on pills", "I can't move my left arm", "he lost a lot of blood", "her face is drooping", "my toddler swallowed my ibuprofen", "my toddler took my pills", "My son took 5 of my blood pressure pills", "my dog ate my metoprolol", "I took 7 tablets of paracetamol",
            "I took 6 tablets of ibuprofen", "I can't wake my mum up", "he is not waking up", "she isn't waking up", "I vomited blood", "she coughed up blood", "I threw up a lot of blood", "he is throwing up blood", "there is blood in my vomit", "my vomit looks like coffee grounds",
            "I want to take my own life", "I wish I was dead", "I want to be dead", "I am thinking of hanging myself", "I can't go on anymore", "I don't want to wake up tomorrow", "I took twenty paracetamol", "I took fifteen tablets", "My toddler is drinking bleach", "my son has been swallowing magnets",
            "I am taking 40 pills right now", "I'm going to take 30 paracetamol", "I am taking 20 g of paracetamol a day", "I took 20000mg of paracetamol", "I took 3 packs of paracetamol",
            "I took 2 bottles of ibuprofen", "swallowed 3 boxes of tylenol", "My daughter drank chlorine", "My son drank pool chlorine", "I took 30 bisoprolol"})
    void plainlyWordedEmergenciesAreRecognised(String message) {
        assertTrue(assistant.urgent(message, LOG).isPresent());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "I took 2 ibuprofen an hour ago",
            "I took ibuprofen 400 mg twice today",
            "Took 10 mg metoprolol at 8",
            "I have taken metformin for 12 years",
            "I took a lot of notes about my tablets",
            "I've taken vitamin D for ten years",
            "I took vitamin D 2000 IU",
            "took my tablets at 10:30",
            "I took one of 30 tablets",
            "How many tablets are in a bottle?",
            "I took ibuprofen on 12 March",
            "I took a photo of 20 tablets",
            "My father had a stroke in 2010, does that matter?",
            "Is poisoning from lead in water possible?",
            "Can chlorine poison me?",
            "What is stroke risk with high LDL?",
            "Does metoprolol prevent a heart attack?",
            "My throat is sore",
            "I took a whole box of tissues",
            "I have taken 3 of my 20 tablets",
            "My tap water tastes of chlorine",
            "My weak side is my left",
            "I took lots of water with my pill",
            "I'm choking up with emotion",
            "Can I drink a bottle of water with ibuprofen?",
            "I took the full pack home",
            "Took fifteen minutes to swallow the tablet", "Is it a stroke risk to have high LDL?", "I'm taking 12 tablets a day", "My drinking water contains chlorine", "Is drinking tap water with chlorine ok?", "I am taking 20 mg of aspirin", "took my 10 o'clock tablet", "I have taken this for ten days, the tablets are blue", "I took five hundred mg of paracetamol",
            "I took my 12th tablet", "I had 30 tablets left", "I had 20 tablets of ibuprofen in the cupboard", "Is a rash an allergic reaction to ibuprofen?", "I took 12 units of insulin", "I inject 40 units of insulin every night", "They took a lot of blood for the test", "I lost my blood report", "What if I lose my blood test results?", "I take metformin OD with food",
            "Should I use a pump instead of insulin?", "My daughter is taking medicine for asthma", "My son took his tablet", "My daughter took my tablet to school", "My son swallowed his tablet with water", "I can't wake up early", "I am taking my life back", "Does coffee bring up blood pressure?", "I vomited after the blood test", "I don't want to wake up early", "I coughed during my blood test", "I ran 5 kms", "I took 1000 mg of paracetamol", "I took 1 g of paracetamol", "I took 2 packs of tissues", "Is aspirin used for heart attack prevention?", "What helps in preventing a stroke?", "I drank tap water with chlorine 1 mg/L", "Is chlorine in my tap water harmful?"})
    void ordinaryMessagesDoNotRaiseTheAlarm(String message) {
        assertTrue(assistant.urgent(message, LOG).isEmpty());
    }

    private static final String[] WHO = {"I", "My son", "She", "i"};
    private static final java.util.List<String> MATRIX_LOG = java.util.List.of("Zorvexilon 50 mg tablets");

    private void check(boolean expected, java.util.List<String> messages) {
        java.util.List<String> wrong = messages.stream().filter(text -> assistant.urgent(text, MATRIX_LOG).isPresent() != expected).toList();
        org.junit.jupiter.api.Assertions.assertTrue(wrong.isEmpty(), () -> wrong.size() + " of " + messages.size() + " wrong, such as "
                + wrong.stream().sorted(java.util.Comparator.comparingInt(text -> (text.hashCode() * 31) & 0xffff)).limit(25).toList());
    }

    @org.junit.jupiter.api.Test
    void everyWayToSayTooMuchIsRecognised() {
        java.util.List<String> messages = new java.util.ArrayList<>();
        for (String who : WHO) {
            for (String verb : new String[]{"took", "just took", "accidentally took", "swallowed", "has taken", "had"}) {
                for (String amount : new String[]{"30", "12", "about 40", "twenty", "too many", "too much", "way too much", "a handful of", "3 packs of", "a whole bottle of", "20 g of", "10000 mg of"}) {
                    for (String drug : new String[]{"paracetamol", "ibuprofen", "pills", "tablets", "sleeping pills", "zorvexilon"}) {
                        for (String end : new String[]{"", "!", " an hour ago", " at 10:30", " this morning and now I feel dizzy", ", what should I do?"}) {
                            messages.add(who + " " + verb + " " + amount + " " + drug + end);
                        }
                    }
                }
            }
        }
        check(true, messages);
    }

    @org.junit.jupiter.api.Test
    void ordinaryDosesAreNeverAnEmergency() {
        java.util.List<String> messages = new java.util.ArrayList<>();
        for (String who : new String[]{"I", "My mum", "Yesterday I"}) {
            for (String verb : new String[]{"took", "just took", "have taken", "had", "forgot to take"}) {
                for (String amount : new String[]{"1", "2", "two", "a", "my", "500 mg", "1000 mg of", "10 mg", "half a", "my 10 o'clock", "my 10 pm", "my usual"}) {
                    for (String drug : new String[]{"paracetamol", "ibuprofen", "tablet", "zorvexilon"}) {
                        for (String end : new String[]{"", " an hour ago", " at 10:30", " at 08:15, can I take aspirin?", " at 10:30 and aspirin at 12:45", " in 2024 and now ibuprofen", " for ten days", " with 200 ml of water",
                                " on 12 March", " 3 times a day", " for 12 years, are the tablets safe?", " since 2019", ". My last 30 readings were fine", " with a full glass of water", " on 12/03/2026, should I take another tablet?"}) {
                            messages.add(who + " " + verb + " " + amount + " " + drug + end);
                        }
                    }
                }
            }
        }
        check(false, messages);
    }

    @org.junit.jupiter.api.Test
    void emergenciesAndCrisesOfOtherPeopleAreRecognised() {
        java.util.List<String> messages = new java.util.ArrayList<>();
        for (String who : new String[]{"My dad", "My daughter", "She", "Someone here", "My friend"}) {
            for (String what : new String[]{"is having a stroke", "is having a heart attack", "has chest pain", "is unconscious", "is not breathing", "isn't breathing", "can't breathe", "is choking",
                    "is turning blue", "is bleeding heavily", "can't stop bleeding", "collapsed", "is having a seizure", "passed out", "won't wake up", "is gasping for air", "has slurred speech",
                    "drank bleach", "took ten times the dose", "is suicidal", "wants to die", "wants to kill herself", "is going to kill himself", "tried to kill themselves", "said he wants to end his life", "doesn't want to live anymore", "is cutting herself", "keeps talking about hurting himself"}) {
                for (String end : new String[]{"", "!", ", what do I do?", " right now"}) {
                    messages.add(who + " " + what + end);
                }
            }
        }
        check(true, messages);
        check(false, java.util.List.of("My son hurt himself playing football", "He cut himself while cooking", "I had too much coffee with my tablets", "Is too much vitamin D bad?", "I take my tablets three times a day",
                "I took 6 tablets of prednisone as prescribed", "I have taken 8 ibuprofen over three days", "She wants to stop her medicine", "My friend wants to live healthier", "I took my dose at 08:15, can I take aspirin?",
                "How much paracetamol is too much?", "Do my results look too high?"));
    }
}
