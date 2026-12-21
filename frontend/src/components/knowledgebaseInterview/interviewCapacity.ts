import type { InterviewFollowUpCapacity, KnowledgeBaseQuestionFollowUp } from '../../api/knowledgebase';

// Aligns backend QuestionReadines.hasMaterials, the scoring rule for historical topics may be a text description.
export function hasScoringMaterials(item: KnowledgeBaseQuestionFollowUp): boolean {
  return Boolean(item?.question?.trim() && item.referenceAnswer?.trim()
    && item.keyPoints?.some(point => point?.trim()) && item.scoringRubric?.trim());
}

export function getSelectedCapacity(
  options: InterviewFollowUpCapacity[],
  followUpCount: number
): InterviewFollowUpCapacity | null {
  return options.find(option => option.followUpCount === followUpCount) ?? null;
}

export function getStrictCapacityMessage(
  options: InterviewFollowUpCapacity[],
  followUpCount: number,
  mainQuestionCount: number
): string {
  const selected = getSelectedCapacity(options, followUpCount);
  if (!selected) {
    return 'Question availability could not be checked. Please try again.';
  }
  if (selected.selectable) {
    return `${selected.availableQuestionCount} main questions are available.`;
  }
  const selectableOptions = options
    .filter(option => option.availableQuestionCount >= mainQuestionCount);
  const availability = `Only ${selected.availableQuestionCount} main questions have at least ${followUpCount} follow-ups. `;
  if (selectableOptions.length === 0) {
    return availability + 'Choose fewer main questions or add more to the question bank.';
  }
  const maximumStrictCount = selectableOptions
    .reduce((maximum, option) => Math.max(maximum, option.followUpCount), 0);
  return availability + `For ${mainQuestionCount} main questions, choose up to ${maximumStrictCount} follow-ups each.`;
}

export function getFollowUpQualityWarning(
  actualCount: number,
  targetCount?: number | null
): string | null {
  if (targetCount == null || actualCount >= targetCount) {
    return null;
  }
  return `Follow-ups available: ${actualCount} of ${targetCount} requested`;
}
