Write {questionCount} draft interview questions for the knowledge base "{knowledgeBaseName}".
Difficulty: {difficulty}. Use at most {categoryLimit} categories.
Generate exactly {followUpCount} follow-ups per question. When zero are requested, return an empty followUps array.
Return a single JSON object with a questions array. Include a category, question, topic summary, reference answer, key points, and scoring rubric for each main question. Give each follow-up its own reference answer, key points, and 100-point rubric.

Existing categories:
{existingCategories}

Examples of questions already asked:
{existingQuestions}

Use the passages below as the sole source of facts:
{context}
