package at.htlleonding.gamebasedlearning.games;

import java.util.Locale;

final class ClueJamWords {
    private ClueJamWords() { }

    static boolean complete(Question question) {
        return question != null && question.answerOptions != null && !question.answerOptions.isEmpty()
                && question.answerOptions.stream().allMatch(option ->
                        option != null && option.text != null && !option.text.isBlank());
    }

    static String key(String word) {
        return word.strip().replaceAll("(?U)\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
