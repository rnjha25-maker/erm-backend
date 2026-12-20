package ermorg.erm.util;

import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ermorg.erm.constant.ErmRevisedImpactBucket;
import ermorg.erm.constant.ErmRiskPriorityBucket;

/**
 * Residual rating, appetite status and review type are free-text columns whose values differ between
 * screens and releases ("MEDIUM", "Very Low", "within-appetite", "Qualitative"). Classification is
 * therefore keyword based on a case and punctuation insensitive form of the stored value.
 */
public final class ErmDashboardValueNormalizer {

	private static final Pattern FIRST_INTEGER = Pattern.compile("\\d+");

	private ErmDashboardValueNormalizer() {
	}

	public static boolean hasValue(String value) {
		return value != null && !value.isBlank();
	}

	public static String normalize(String value) {
		if (value == null) {
			return "";
		}
		return value.toUpperCase().replaceAll("[^A-Z0-9]", "");
	}

	public static boolean isCriticalRating(String residualRiskRating) {
		return normalize(residualRiskRating).contains("CRITICAL");
	}

	public static boolean isWithinAppetite(String riskAppetiteStatus) {
		return normalize(riskAppetiteStatus).contains("WITHIN");
	}

	public static boolean isToleranceBreached(String riskAppetiteStatus) {
		String normalized = normalize(riskAppetiteStatus);
		return normalized.contains("BREACH") || normalized.contains("EXCEED") || normalized.contains("OUTSIDE");
	}

	public static boolean isQuantitative(String type) {
		return normalize(type).contains("QUANTITATIVE");
	}

	public static boolean isQualitative(String type) {
		return normalize(type).contains("QUALITATIVE");
	}

	public static ErmRiskPriorityBucket priorityBucket(String riskPriority) {
		return ErmRiskPriorityBucket.forValue(riskPriority);
	}

	/** Match the assessment form's priority labels and score bands when the label is missing. */
	public static ErmRiskPriorityBucket resolvePriority(String priority, Object criteria, Object score) {
		ErmRiskPriorityBucket bucket = priorityBucket(priority);
		if (bucket != null) return bucket;
		if ("CRITICAL".equals(normalize(priority))) return ErmRiskPriorityBucket.VERY_HIGH;
		if (criteria != null) {
			switch (criteria.toString().trim()) {
			case "1": return ErmRiskPriorityBucket.VERY_LOW;
			case "2": return ErmRiskPriorityBucket.LOW;
			case "3": return ErmRiskPriorityBucket.MODERATE;
			case "4": return ErmRiskPriorityBucket.HIGH;
			case "5": return ErmRiskPriorityBucket.VERY_HIGH;
			default: break;
			}
		}
		if (score != null) {
			try {
				double value = Double.parseDouble(score.toString().trim());
				if (Double.isFinite(value) && value > 0) {
					if (value <= 50) return ErmRiskPriorityBucket.VERY_LOW;
					if (value <= 100) return ErmRiskPriorityBucket.LOW;
					if (value <= 150) return ErmRiskPriorityBucket.MODERATE;
					if (value <= 200) return ErmRiskPriorityBucket.HIGH;
					return ErmRiskPriorityBucket.VERY_HIGH;
				}
			} catch (NumberFormatException ignored) { }
		}
		return null;
	}

	/**
	 * Collapses casing and spacing variants of a rating into one bucket key, so "High", "HIGH" and
	 * "high" all become "HIGH". Returns null for blank and unassessed values.
	 */
	public static String ratingKey(String rating) {
		if (!hasValue(rating)) {
			return null;
		}
		String key = rating.trim().replaceAll("\\s+", " ").toUpperCase();
		return "UNASSESSED".equals(key) ? null : key;
	}

	/** Title cased display label for a rating key: "VERY HIGH" becomes "Very High". */
	public static String ratingLabel(String ratingKey) {
		if (!hasValue(ratingKey)) {
			return ratingKey;
		}
		StringBuilder label = new StringBuilder(ratingKey.length());
		for (String word : ratingKey.trim().split(" ")) {
			if (word.isEmpty()) {
				continue;
			}
			if (label.length() > 0) {
				label.append(' ');
			}
			label.append(Character.toUpperCase(word.charAt(0)))
					.append(word.substring(1).toLowerCase());
		}
		return label.toString();
	}

	/** Handles both plain scores ("18") and range style values ("17-20"). */
	public static ErmRevisedImpactBucket impactBucket(String reviseImpactScore) {
		Integer score = firstInteger(reviseImpactScore);
		return score == null ? null : ErmRevisedImpactBucket.forScore(score);
	}

	/**
	 * Matches a stored value against candidate keywords, preferring the longest keyword that matches.
	 * Declaration order therefore carries no meaning: "VERYLOW" wins over "LOW" and "LESSLIKELY" over
	 * "LIKELY" regardless of how the candidates are ordered.
	 */
	public static <T> T matchLongestKeyword(String value, T[] candidates, Function<T, String[]> keywordsOf) {
		String normalized = normalize(value);
		if (normalized.isEmpty()) {
			return null;
		}
		T match = null;
		int matchedLength = -1;
		for (T candidate : candidates) {
			for (String keyword : keywordsOf.apply(candidate)) {
				if (keyword.length() > matchedLength && normalized.contains(keyword)) {
					match = candidate;
					matchedLength = keyword.length();
				}
			}
		}
		return match;
	}

	public static Integer firstInteger(String value) {
		if (!hasValue(value)) {
			return null;
		}
		Matcher matcher = FIRST_INTEGER.matcher(value);
		if (!matcher.find()) {
			return null;
		}
		try {
			return Integer.valueOf(matcher.group());
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
