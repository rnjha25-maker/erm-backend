package ermorg.erm.serviceimpl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ermorg.erm.constant.ErmRevisedImpactBucket;
import ermorg.erm.constant.ErmRiskPriorityBucket;
import ermorg.erm.constant.RiskAcceptanceLevel;
import ermorg.erm.dto.response.ErmDashboardSummaryV2Response;
import ermorg.erm.dto.response.ErmFinancialExposureRow;
import ermorg.erm.dto.response.ErmGroupBreakdown;
import ermorg.erm.dto.response.NamedCount;
import ermorg.erm.model.Risk;
import ermorg.erm.model.RiskAssessment;
import ermorg.erm.model.RiskReview;
import ermorg.erm.repository.RiskReviewRepository;
import ermorg.erm.util.ErmDashboardPeriodBounds;
import ermorg.erm.util.ErmDashboardValueNormalizer;
import lombok.RequiredArgsConstructor;

/**
 * Builds the erm-summary-v2 cards. Every review driven number is taken from a single review per risk,
 * so a risk contributes at most 1 to one bucket of any given field.
 */
@Service
@RequiredArgsConstructor
public class ErmDashboardV2Service {

	private static final String UNKNOWN = "UNKNOWN";
	private static final String NONE = "NONE";

	private final RiskReviewRepository riskReviewRepository;

	private final ErmRiskHeatmapBuilder ermRiskHeatmapBuilder;

	@Transactional(readOnly = true)
	public ErmDashboardSummaryV2Response build(Long organizationId, List<Risk> risks,
			ErmDashboardPeriodBounds bounds, Map<String, String> companyLabels, Map<String, String> branchLabels,
			Map<String, String> functionLabels, Map<String, String> ownerLabels) {

		ErmDashboardSummaryV2Response response = new ErmDashboardSummaryV2Response();
		response.setHighRiskKris(risks.size());
		if (risks.isEmpty()) {
			// The fixed bucket cards still emit their zero buckets so chart categories stay stable.
			response.setRiskSummaryByImpact(buildImpactBuckets(risks, Map.of()));
			response.setRiskSummaryPriorityBased(buildPriorityBuckets(risks));
			response.setQualitativeAndQuantitativeAnalysis(buildAnalysisTypeCounts(risks, Map.of()));
			response.setRiskHeatmap(ermRiskHeatmapBuilder.buildEmpty());
			return response;
		}

		ReviewData reviewData = loadReviewData(organizationId, risks, bounds);
		Map<Long, RiskReview> reviewByRiskId = reviewData.latestByRiskId();

		response.setErmRiskSummary(countBy(risks, ErmDashboardV2Service::categoryKey, Map.of()));
		response.setRiskSummary(countBy(risks, ErmDashboardV2Service::riskRegisterTypeKey, Map.of()));
		response.setRiskSummaryByImpact(buildImpactBuckets(risks, reviewByRiskId));
		response.setRiskSummaryPriorityBased(buildPriorityBuckets(risks));
		response.setRiskTreatmentStrategy(buildTreatmentStrategyCounts(risks));
		response.setRiskRatingStatusOverview(buildResidualRatingCounts(reviewData.all()));
		response.setQualitativeAndQuantitativeAnalysis(buildAnalysisTypeCounts(risks, reviewByRiskId));
		response.setRiskSummaryBySource(countBy(risks, ErmDashboardV2Service::riskSourceKey, Map.of()));

		response.setRiskRatingByLocation(
				buildRatingGroups(risks, reviewByRiskId, ErmDashboardV2Service::branchKey, branchLabels));
		response.setFunctionWiseRiskRatingSummary(
				buildRatingGroups(risks, reviewByRiskId, ErmDashboardV2Service::functionKey, functionLabels));
		response.setRiskRatingBycategory(
				buildRatingGroups(risks, reviewByRiskId, ErmDashboardV2Service::categoryKey, Map.of()));
		response.setRiskRatingByOwner(
				buildRatingGroups(risks, reviewByRiskId, ErmDashboardV2Service::ownerKey, ownerLabels));
		response.setRiskRatingByGroupCompany(
				buildCompanyRatingGroups(risks, reviewByRiskId, companyLabels));

		response.setFinancialExposureByRisk(buildFinancialExposure(risks, reviewByRiskId));
		response.setRiskHeatmap(ermRiskHeatmapBuilder.build(risks, reviewByRiskId, ownerLabels));

		populateDerivedCounts(response, risks, reviewByRiskId);
		return response;
	}

	/**
	 * One query serves both views: the grouped cards use the latest review per risk, while the rating
	 * status overview counts every review row in the period.
	 */
	private ReviewData loadReviewData(Long organizationId, List<Risk> risks, ErmDashboardPeriodBounds bounds) {

		List<Long> riskIds = risks.stream().map(Risk::getId).toList();
		List<RiskReview> reviews = riskReviewRepository.findForRiskRegister(organizationId, riskIds,
				bounds.getStartInclusive(), bounds.getEndInclusive());

		Map<Long, RiskReview> latestByRiskId = new HashMap<>();
		for (RiskReview review : reviews) {
			if (review.getRisk() == null) {
				continue;
			}
			Long riskId = review.getRisk().getId();
			RiskReview current = latestByRiskId.get(riskId);
			if (current == null || review.getId() > current.getId()) {
				latestByRiskId.put(riskId, review);
			}
		}
		return new ReviewData(reviews, latestByRiskId);
	}

	private record ReviewData(List<RiskReview> all, Map<Long, RiskReview> latestByRiskId) {
	}

	private List<NamedCount> buildImpactBuckets(List<Risk> risks, Map<Long, RiskReview> reviewByRiskId) {
		Map<ErmRevisedImpactBucket, Long> counts = new EnumMap<>(ErmRevisedImpactBucket.class);
		for (Risk risk : risks) {
			RiskReview review = reviewByRiskId.get(risk.getId());
			if (review == null) {
				continue;
			}
			ErmRevisedImpactBucket bucket = ErmDashboardValueNormalizer.impactBucket(review.getReviseImpactScore());
			if (bucket != null) {
				counts.merge(bucket, 1L, Long::sum);
			}
		}

		List<NamedCount> buckets = new ArrayList<>();
		for (ErmRevisedImpactBucket bucket : ErmRevisedImpactBucket.values()) {
			buckets.add(new NamedCount(bucket.name(), counts.getOrDefault(bucket, 0L), bucket.getDisplayLabel()));
		}
		return buckets;
	}

	private List<NamedCount> buildPriorityBuckets(List<Risk> risks) {
		Map<ErmRiskPriorityBucket, Long> counts = new EnumMap<>(ErmRiskPriorityBucket.class);
		for (Risk risk : risks) {
			for (RiskAssessment assessment : activeAssessments(risk)) {
				ErmRiskPriorityBucket bucket = ErmDashboardValueNormalizer
						.resolvePriority(assessment.getRiskPriority(), assessment.getResidualRiskRatingCriteria(),
								assessment.getRiskRatingScore());
				if (bucket != null) {
					counts.merge(bucket, 1L, Long::sum);
				}
			}
		}

		List<NamedCount> buckets = new ArrayList<>();
		for (ErmRiskPriorityBucket bucket : ErmRiskPriorityBucket.values()) {
			buckets.add(new NamedCount(bucket.name(), counts.getOrDefault(bucket, 0L), bucket.getDisplayLabel()));
		}
		return buckets;
	}

	private List<NamedCount> buildTreatmentStrategyCounts(List<Risk> risks) {
		Map<String, Long> counts = new HashMap<>();
		for (Risk risk : risks) {
			for (RiskAssessment assessment : activeAssessments(risk)) {
				if (ErmDashboardValueNormalizer.hasValue(assessment.getRiskTreatmentStrategy())) {
					counts.merge(assessment.getRiskTreatmentStrategy().trim(), 1L, Long::sum);
				}
			}
		}
		return toNamedCounts(counts, Map.of());
	}

	/** Counts every review row in the period, so a risk reviewed twice contributes twice. */
	private List<NamedCount> buildResidualRatingCounts(List<RiskReview> reviews) {
		Map<String, Long> counts = new HashMap<>();
		for (RiskReview review : reviews) {
			String ratingKey = ErmDashboardValueNormalizer.ratingKey(review.getResidualRiskRating());
			if (ratingKey != null) {
				counts.merge(ratingKey, 1L, Long::sum);
			}
		}

		List<NamedCount> namedCounts = new ArrayList<>();
		counts.entrySet().stream()
				.sorted(Comparator.comparing(Map.Entry::getKey, ErmDashboardV2Service::compareGroupKeys))
				.forEach(entry -> namedCounts.add(new NamedCount(entry.getKey(), entry.getValue(),
						ErmDashboardValueNormalizer.ratingLabel(entry.getKey()))));
		return namedCounts;
	}

	/** Two fixed buckets from the review type; any other stored value is ignored. */
	private List<NamedCount> buildAnalysisTypeCounts(List<Risk> risks, Map<Long, RiskReview> reviewByRiskId) {
		long quantitative = 0;
		long qualitative = 0;
		for (Risk risk : risks) {
			RiskReview review = reviewByRiskId.get(risk.getId());
			RiskAssessment assessment = latestAssessment(risk);
			String analysisType = review != null && ErmDashboardValueNormalizer.hasValue(review.getReviewType())
					? review.getReviewType()
					: assessment == null ? null : assessment.getRiskAnalysisType();
			if (ErmDashboardValueNormalizer.isQuantitative(analysisType)) {
				quantitative++;
			} else if (ErmDashboardValueNormalizer.isQualitative(analysisType)) {
				qualitative++;
			}
		}
		return List.of(new NamedCount("QUANTITATIVE", quantitative, "Quantitative"),
				new NamedCount("QUALITATIVE", qualitative, "Qualitative"));
	}

	private List<ErmGroupBreakdown> buildRatingGroups(List<Risk> risks, Map<Long, RiskReview> reviewByRiskId,
			Function<Risk, String> keyResolver, Map<String, String> labels) {

		Map<String, Map<String, Long>> ratingsByGroup = new HashMap<>();
		for (Risk risk : risks) {
			String groupKey = keyResolver.apply(risk);
			Map<String, Long> ratings = ratingsByGroup.computeIfAbsent(groupKey, k -> new HashMap<>());
			String rating = residualRating(risk, reviewByRiskId);
			if (rating != null) {
				ratings.merge(rating, 1L, Long::sum);
			}
		}

		List<ErmGroupBreakdown> groups = new ArrayList<>();
		ratingsByGroup.forEach((groupKey, ratings) -> {
			ErmGroupBreakdown group = new ErmGroupBreakdown();
			group.setKey(groupKey);
			group.setDisplayLabel(labels.getOrDefault(groupKey, groupKey));
			group.setTotal(ratings.values().stream().mapToLong(Long::longValue).sum());
			group.setBreakdown(toNamedCounts(ratings, Map.of()));
			groups.add(group);
		});
		groups.sort(Comparator.comparing(ErmGroupBreakdown::getKey, ErmDashboardV2Service::compareGroupKeys));
		return groups;
	}

	/** Company groups keep the full risk count as total, including risks without a review. */
	private List<ErmGroupBreakdown> buildCompanyRatingGroups(List<Risk> risks, Map<Long, RiskReview> reviewByRiskId,
			Map<String, String> companyLabels) {

		Map<String, Long> totals = new HashMap<>();
		for (Risk risk : risks) {
			totals.merge(companyKey(risk), 1L, Long::sum);
		}

		List<ErmGroupBreakdown> groups = buildRatingGroups(risks, reviewByRiskId, ErmDashboardV2Service::companyKey,
				companyLabels);
		groups.forEach(group -> group.setTotal(totals.getOrDefault(group.getKey(), group.getTotal())));
		return groups;
	}

	private List<ErmFinancialExposureRow> buildFinancialExposure(List<Risk> risks,
			Map<Long, RiskReview> reviewByRiskId) {

		List<ErmFinancialExposureRow> rows = new ArrayList<>();
		for (Risk risk : risks) {
			RiskReview review = reviewByRiskId.get(risk.getId());
			RiskAssessment assessment = review == null ? latestAssessment(risk) : null;
			if (!isQuantitative(risk, review)) {
				continue;
			}

			// A review is the current source when one exists. Do not backfill a missing review
			// ALE from an older assessment; use assessment values only before the first review.
			Double annualLossExpectancy = review != null ? review.getAnnualLossExpectancy()
					: assessment == null ? null : assessment.getYearlyLossExpectancy();
			if (annualLossExpectancy == null) {
				continue;
			}
			String currency = review != null ? review.getCurrency()
					: assessment == null ? null : assessment.getCurrency();
			rows.add(new ErmFinancialExposureRow(risk.getId(), risk.getRisktitle(), annualLossExpectancy, currency));
		}
		rows.sort(Comparator.comparing(ErmFinancialExposureRow::getAnnualLossExpectancy).reversed());
		return rows;
	}

	private void populateDerivedCounts(ErmDashboardSummaryV2Response response, List<Risk> risks,
			Map<Long, RiskReview> reviewByRiskId) {

		Map<String, Long> appetiteStatusCounts = new HashMap<>();
		Map<String, Long> acceptanceLevelCounts = new HashMap<>();
		long critical = 0;
		long withinAppetite = 0;
		long toleranceBreached = 0;
		long acceptable = 0;
		long unacceptable = 0;

		for (Risk risk : risks) {
			RiskReview review = reviewByRiskId.get(risk.getId());

			if (ErmDashboardValueNormalizer.isCriticalRating(residualRating(risk, reviewByRiskId))) {
				critical++;
			}

			String appetiteStatus = appetiteStatus(risk, review);
			if (appetiteStatus != null) {
				appetiteStatusCounts.merge(appetiteStatus, 1L, Long::sum);
				if (ErmDashboardValueNormalizer.isWithinAppetite(appetiteStatus)) {
					withinAppetite++;
				}
				if (ErmDashboardValueNormalizer.isToleranceBreached(appetiteStatus)) {
					toleranceBreached++;
				}
			}

			RiskAcceptanceLevel acceptanceLevel = acceptanceLevel(risk, review);
			if (acceptanceLevel != null) {
				acceptanceLevelCounts.merge(acceptanceLevel.name(), 1L, Long::sum);
				if (acceptanceLevel == RiskAcceptanceLevel.UNACCEPTABLE_RISK) {
					unacceptable++;
				} else {
					acceptable++;
				}
			}
		}

		response.setTotalKris(critical);
		response.setWithinRiskAppetite(withinAppetite);
		response.setRiskToleranceBreached(toleranceBreached);
		response.setOverdueEvaluations(acceptable);
		response.setUpcomingReview(unacceptable);
		response.setRiskAppetiteStatusCounts(toNamedCounts(appetiteStatusCounts, Map.of()));
		response.setRiskAcceptanceLevelCounts(toNamedCounts(acceptanceLevelCounts, Map.of()));
	}

	private String residualRating(Risk risk, Map<Long, RiskReview> reviewByRiskId) {
		RiskReview review = reviewByRiskId.get(risk.getId());
		if (review == null || !ErmDashboardValueNormalizer.hasValue(review.getResidualRiskRating())) {
			return null;
		}
		return review.getResidualRiskRating().trim();
	}

	private String appetiteStatus(Risk risk, RiskReview review) {
		if (review != null && ErmDashboardValueNormalizer.hasValue(review.getRiskAppetiteStatus())) {
			return review.getRiskAppetiteStatus().trim();
		}
		return ErmDashboardValueNormalizer.hasValue(risk.getRiskAppetiteStatus())
				? risk.getRiskAppetiteStatus().trim()
				: null;
	}

	private RiskAcceptanceLevel acceptanceLevel(Risk risk, RiskReview review) {
		if (review != null && review.getRiskAcceptanceLevel() != null) {
			return review.getRiskAcceptanceLevel();
		}
		return risk.getRiskAcceptanceLevel();
	}

	private boolean isQuantitative(Risk risk, RiskReview review) {
		if (review != null && ErmDashboardValueNormalizer.hasValue(review.getReviewType())) {
			return ErmDashboardValueNormalizer.isQuantitative(review.getReviewType());
		}
		RiskAssessment assessment = latestAssessment(risk);
		return assessment != null && ErmDashboardValueNormalizer.isQuantitative(assessment.getRiskAnalysisType());
	}

	private static RiskAssessment latestAssessment(Risk risk) {
		return activeAssessments(risk).stream()
				.max(Comparator.comparing(RiskAssessment::getId, Comparator.nullsLast(Long::compareTo)))
				.orElse(null);
	}

	private static List<RiskAssessment> activeAssessments(Risk risk) {
		if (risk.getRiskAssessments() == null) {
			return List.of();
		}
		return risk.getRiskAssessments().stream()
				.filter(assessment -> !Boolean.TRUE.equals(assessment.getDeleted()))
				.toList();
	}

	private List<NamedCount> countBy(List<Risk> risks, Function<Risk, String> keyResolver,
			Map<String, String> labels) {

		Map<String, Long> counts = new HashMap<>();
		for (Risk risk : risks) {
			counts.merge(keyResolver.apply(risk), 1L, Long::sum);
		}
		return toNamedCounts(counts, labels);
	}

	private static List<NamedCount> toNamedCounts(Map<String, Long> counts, Map<String, String> labels) {
		Map<String, Long> sorted = new LinkedHashMap<>();
		counts.entrySet().stream()
				.sorted(Comparator.comparing(Map.Entry::getKey, ErmDashboardV2Service::compareGroupKeys))
				.forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));

		List<NamedCount> namedCounts = new ArrayList<>(sorted.size());
		sorted.forEach((key, count) -> namedCounts.add(new NamedCount(key, count, labels.getOrDefault(key, key))));
		return namedCounts;
	}

	/** Unassigned and unknown buckets sort last so charts start with real data. */
	private static int compareGroupKeys(String a, String b) {
		boolean aPlaceholder = NONE.equals(a) || UNKNOWN.equals(a);
		boolean bPlaceholder = NONE.equals(b) || UNKNOWN.equals(b);
		if (aPlaceholder != bPlaceholder) {
			return aPlaceholder ? 1 : -1;
		}
		return a.compareTo(b);
	}

	private static String categoryKey(Risk risk) {
		return risk.getCategory() == null ? UNKNOWN : risk.getCategory().name();
	}

	private static String riskRegisterTypeKey(Risk risk) {
		return ErmDashboardValueNormalizer.hasValue(risk.getRiskRegisterType()) ? risk.getRiskRegisterType().trim()
				: UNKNOWN;
	}

	private static String riskSourceKey(Risk risk) {
		return ErmDashboardValueNormalizer.hasValue(risk.getRiskSource()) ? risk.getRiskSource().trim() : UNKNOWN;
	}

	private static String branchKey(Risk risk) {
		return risk.getBranchId() == null ? NONE : String.valueOf(risk.getBranchId());
	}

	private static String functionKey(Risk risk) {
		return risk.getFunction() == null ? NONE : String.valueOf(risk.getFunction());
	}

	private static String companyKey(Risk risk) {
		return risk.getCompanyId() == null ? NONE : String.valueOf(risk.getCompanyId());
	}

	private static String ownerKey(Risk risk) {
		return risk.getRiskOwner() == null ? NONE : String.valueOf(risk.getRiskOwner().getId());
	}
}
