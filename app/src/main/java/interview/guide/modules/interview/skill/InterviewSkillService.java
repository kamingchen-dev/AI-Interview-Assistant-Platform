package interview.guide.modules.interview.skill;

import interview.guide.common.ai.LlmProviderRegistry;
import interview.guide.common.ai.PromptSanitizer;
import interview.guide.common.ai.PromptSecurityConstants;
import interview.guide.common.ai.StructuredOutputInvoker;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.openai.OpenAiChatModel.ResponseFormat;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interview orientation Skill management: classification distribution, Refences injection, custom-based Skyl construction.
 *
 * Complementarity with SkillsTool: SkillsTool is responsible for the LLM loading persona on demand,
 * This class is responsible for the backend resolution of the classification configuration (kill.meta.yml) and the bulk injection of references to Prompt.
 */
@Slf4j
@Service
public class InterviewSkillService {

    public static final String CUSTOM_SKILL_ID = "custom";

    private static final int MIN_JD_LENGTH = 50;
    private static final int MAX_CATEGORY_LABEL_LENGTH = 50;
    private static final int MAX_CATEGORY_KEY_LENGTH = 50;

    private static final Pattern FRONT_MATTER_PATTERN = Pattern.compile("(?s)^---\\s*\\n(.*?)\\n---\\s*\\n?(.*)$");
    private static final Pattern SKILL_ID_PATTERN = Pattern.compile(".*/skills/([^/]+)/SKILL\\.md$");
    private static final String SKILL_META_FILE = "skill.meta.yml";
    private static final String JD_PARSE_SYSTEM_PROMPT_PATH = "classpath:prompts/jd-parse-system.st";

    private static final int MAX_REFERENCE_SECTION_CHARS = 12000;
    private static final int MAX_EVALUATION_REFERENCE_SECTION_CHARS = 6000;
    private static final int MAX_SINGLE_REFERENCE_CHARS = 3000;

    private final LlmProviderRegistry llmProviderRegistry;
    private final StructuredOutputInvoker structuredOutputInvoker;
    private final BeanOutputConverter<CategoryListDTO> jdOutputConverter;
    private final PromptTemplate jdSystemPromptTemplate;
    private final ResourceLoader resourceLoader;
    private final PromptSanitizer promptSanitizer;

    /** Preset Scill Registration Form from glass:kills/{skillId}/SKILL.md Load */
    private final Map<String, InterviewSkillProperties.SkillDefinition> presetRegistry = new TreeMap<>();

    /** Reference Cache (crasspath resource immutable, re-used once loaded) */
    private final Map<String, String> referenceCache = new ConcurrentHashMap<>();

    /** Global category key {ref filename, whether or not share) map, build on startup, then read only */
    private final Map<String, RefMapping> categoryRefIndex = new HashMap<>();

    /** JD parsing reference list Markdown table, generated once on startup */
    private String cachedReferenceFileList;

    record RefMapping(String ref, boolean shared, String sourceSkillId) {}

    public InterviewSkillService(LlmProviderRegistry llmProviderRegistry,
                                 StructuredOutputInvoker structuredOutputInvoker,
                                 ResourceLoader resourceLoader,
                                 PromptSanitizer promptSanitizer) throws IOException {
        this.llmProviderRegistry = llmProviderRegistry;
        this.structuredOutputInvoker = structuredOutputInvoker;
        this.resourceLoader = resourceLoader;
        this.promptSanitizer = promptSanitizer;
        this.jdOutputConverter = new BeanOutputConverter<>(CategoryListDTO.class) {};
        this.jdSystemPromptTemplate = new PromptTemplate(loadClasspathPrompt(JD_PARSE_SYSTEM_PROMPT_PATH));
    }

    @PostConstruct
    void loadPresetSkills() throws IOException {
        var resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath:skills/*/SKILL.md");
        Yaml yaml = new Yaml();

        for (Resource resource : resources) {
            String skillId = extractSkillId(resource);
            if (skillId == null || "_shared".equals(skillId)) {
                continue;
            }

            InterviewSkillProperties.SkillDefinition def = parseSkillDefinition(skillId, resource, yaml);
            if (def.getName() == null || def.getName().isBlank()) {
                log.warn("Skipped invalid Skill (shortname): {}", skillId);
                continue;
            }

            presetRegistry.put(skillId, def);
            log.info("Load presets: {} ({})", skillId, def.getName());
        }

        log.info("Loaded {} Preset, Skill.", presetRegistry.size());

        buildCategoryRefIndex();
        cachedReferenceFileList = buildReferenceFileList();
    }

    private void buildCategoryRefIndex() {
        categoryRefIndex.clear();
        for (var entry : presetRegistry.entrySet()) {
            InterviewSkillProperties.SkillDefinition def = entry.getValue();
            if (def.getCategories() == null) continue;
            for (InterviewSkillProperties.CategoryDef cat : def.getCategories()) {
                if (cat.getRef() != null && !cat.getRef().isBlank() && cat.getKey() != null) {
                    categoryRefIndex.putIfAbsent(cat.getKey(),
                        new RefMapping(cat.getRef(), Boolean.TRUE.equals(cat.getShared()), entry.getKey()));
                }
            }
        }
        log.info("Build category & representation map: {} Entry", categoryRefIndex.size());
    }

    public List<SkillDTO> getAllSkills() {
        return presetRegistry.entrySet().stream()
            .map(e -> toSkillDTO(e.getKey(), e.getValue()))
            .toList();
    }

    public SkillDTO getSkill(String skillId) {
        InterviewSkillProperties.SkillDefinition preset = presetRegistry.get(skillId);
        if (preset != null) {
            return toSkillDTO(skillId, preset);
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "No interview topics found: " + skillId);
    }

    /**
     * Builds custom SkyllDTO from JD resolution.
     * Through thecustomCategories, try matching the reference file in the categoryRefIndex.
     */
    public SkillDTO buildCustomSkill(List<CategoryDTO> customCategories, String jdText) {
        List<SkillCategoryDTO> categories = customCategories.stream()
            .filter(cat -> cat.key() != null && cat.label() != null)
            .map(cat -> {
                String safeKey = sanitizeCategoryKey(cat.key());
                String safeLabel = sanitizeCategoryLabel(cat.label());
                RefMapping refMapping = categoryRefIndex.get(safeKey);
                if (refMapping != null) {
                    if (!refMapping.ref().equals(cat.ref())
                        || refMapping.shared() != Boolean.TRUE.equals(cat.shared())) {
                        log.info("JD Classification correction has been locally mapd: key={}, modelRef={}, modelShared={}, mappedRef={}, mappedShared={}",
                            safeKey, cat.ref(), cat.shared(), refMapping.ref(), refMapping.shared());
                    }
                    return new SkillCategoryDTO(safeKey, safeLabel, cat.priority(),
                        refMapping.ref(), refMapping.shared());
                }
                return new SkillCategoryDTO(safeKey, safeLabel, cat.priority(),
                    cat.ref(), Boolean.TRUE.equals(cat.shared()));
            })
            .toList();

        long matchedCount = categories.stream().filter(c -> c.ref() != null && !c.ref().isBlank()).count();
        log.info("Build custom: {} Sub-classifications, {} Match to Reference", categories.size(), matchedCount);

        return new SkillDTO(CUSTOM_SKILL_ID, "Custom Interview (JD Parsing)",
            "Orientation of interviews based on job description", categories,
            false, jdText, null, null);
    }

    public List<CategoryDTO> parseJd(String jdText) {
        if (jdText == null || jdText.length() < MIN_JD_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "JD Too Little Content (at least) " + MIN_JD_LENGTH + " Please try again after the addition.");
        }

        log.info("Starting parse JD, length: {}", jdText.length());

        ChatClient chatClient = llmProviderRegistry.getPlainChatClient().mutate()
            .defaultOptions(OpenAiChatOptions.builder()
                .responseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build()))
            .build();
        String systemPrompt = jdSystemPromptTemplate.render(Map.of(
            "referenceFileList", cachedReferenceFileList
        )) + "\n\n" + jdOutputConverter.getFormat();
        String userPrompt = PromptSecurityConstants.DATA_BOUNDARY_INSTRUCTION + "\n"
            + "Job description:\n"
            + promptSanitizer.wrapWithDelimiters("jd", promptSanitizer.sanitize(jdText));

        try {
            CategoryListDTO result = structuredOutputInvoker.invoke(
                chatClient, systemPrompt, userPrompt, jdOutputConverter,
                ErrorCode.AI_SERVICE_ERROR, "Could not parse the job description. ", "JD Parsing", log
            );

            if (result == null || result.categories() == null || result.categories().isEmpty()) {
                throw new BusinessException(ErrorCode.AI_SERVICE_ERROR, "JD parsing results are empty. Please try again.");
            }

            long refMatched = result.categories().stream().filter(c -> c.ref() != null && !c.ref().isBlank()).count();
            log.info("JD parsing complete: {} A direction, {} Match to Reference", result.categories().size(), refMatched);
            return result.categories();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("JD parsing failed: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.AI_SERVICE_ERROR, "Could not parse the job description. Try again or select a preset track.");
        }
    }

    private String buildReferenceFileList() {
        // Collect all de-weighted reference files (filename Markdown Table Line)
        Map<String, String> refDescriptions = new LinkedHashMap<>();
        for (var entry : presetRegistry.entrySet()) {
            String skillName = entry.getValue().getDisplayName() != null
                ? entry.getValue().getDisplayName() : entry.getValue().getName();
            if (entry.getValue().getCategories() == null) continue;
            for (InterviewSkillProperties.CategoryDef cat : entry.getValue().getCategories()) {
                if (cat.getRef() != null && !cat.getRef().isBlank()) {
                    refDescriptions.putIfAbsent(cat.getRef(),
                        "| " + cat.getRef()
                            + " | " + (Boolean.TRUE.equals(cat.getShared()) ? "shared" : "skill-local")
                            + " | " + skillName
                            + " | " + cat.getLabel() + " |\n");
                }
            }
        }

        if (refDescriptions.isEmpty()) {
            return "(No reference documents available)";
        }

        StringBuilder sb = new StringBuilder("| Filename | Scope | Source | Overwrite Contents |\n");
        sb.append("|--------|------|-------------|----------|\n");
        for (String row : refDescriptions.values()) {
            sb.append(row);
        }
        return sb.toString();
    }

    public Map<String, Integer> calculateAllocation(String skillId, int totalQuestions) {
        return calculateAllocation(getSkill(skillId).categories(), totalQuestions);
    }

    public Map<String, Integer> calculateAllocation(List<SkillCategoryDTO> categories, int totalQuestions) {
        List<SkillCategoryDTO> alwaysOneCats = new ArrayList<>();
        List<SkillCategoryDTO> coreCats = new ArrayList<>();
        List<SkillCategoryDTO> normalCats = new ArrayList<>();

        for (SkillCategoryDTO cat : categories) {
            switch (cat.priority()) {
                case "ALWAYS_ONE" -> alwaysOneCats.add(cat);
                case "CORE" -> coreCats.add(cat);
                default -> normalCats.add(cat);
            }
        }

        Map<String, Integer> allocation = new LinkedHashMap<>();
        int remaining = totalQuestions;

        // Phase 1: ALWAYS_ONE 1 question each
        for (SkillCategoryDTO cat : alwaysOneCats) {
            if (remaining > 0) {
                allocation.put(cat.key(), 1);
                remaining--;
            }
        }

        // Phase 2: First give all categories 1 question (CORE priority) to ensure coverage
        for (SkillCategoryDTO cat : coreCats) {
            if (remaining > 0) {
                allocation.put(cat.key(), 1);
                remaining--;
            }
        }
        for (SkillCategoryDTO cat : normalCats) {
            if (remaining > 0) {
                allocation.put(cat.key(), 1);
                remaining--;
            }
        }

        // Chance 3: Remaining slots are assigned according to the CORE priority rotation
        while (remaining > 0) {
            for (SkillCategoryDTO cat : coreCats) {
                if (remaining <= 0) break;
                allocation.merge(cat.key(), 1, Integer::sum);
                remaining--;
            }
            for (SkillCategoryDTO cat : normalCats) {
                if (remaining <= 0) break;
                allocation.merge(cat.key(), 1, Integer::sum);
                remaining--;
            }
            if (coreCats.isEmpty() && normalCats.isEmpty()) break;
        }

        // Ensure that all categories appear in allocation
        for (SkillCategoryDTO cat : coreCats) {
            allocation.putIfAbsent(cat.key(), 0);
        }
        for (SkillCategoryDTO cat : normalCats) {
            allocation.putIfAbsent(cat.key(), 0);
        }

        log.debug("Title Allocation: total={}, allocation={}", totalQuestions, allocation);
        return allocation;
    }

    public String buildAllocationDescription(Map<String, Integer> allocation, List<SkillCategoryDTO> categories) {
        StringBuilder sb = new StringBuilder();
        for (SkillCategoryDTO cat : categories) {
            int count = allocation.getOrDefault(cat.key(), 0);
            if (count > 0) {
                sb.append("| ").append(cat.label()).append(" | ").append(count).append(" Title | ").append(cat.priority()).append(" |\n");
            }
        }
        return sb.toString();
    }

    public String buildReferenceSection(SkillDTO skill, Map<String, Integer> allocation) {
        return buildReferenceSectionInternal(
            skill,
            category -> allocation.getOrDefault(category.key(), 0) > 0,
            MAX_REFERENCE_SECTION_CHARS
        );
    }

    /**
     * Reference baseline for the assessment phase: No caps are allocated to cover all configured classifications of reference under this skill.
     */
    public String buildEvaluationReferenceSection(String skillId) {
        SkillDTO skill = getSkill(skillId);
        return buildReferenceSectionInternal(
            skill,
            category -> true,
            MAX_EVALUATION_REFERENCE_SECTION_CHARS
        );
    }

    /**
     * The security version of the reference baseline for the assessment: skillId returns the empty string when empty or when loading failed, without dropping the anomaly.
     */
    public String buildEvaluationReferenceSectionSafe(String skillId) {
        if (skillId == null || skillId.isBlank()) {
            return "";
        }
        try {
            return buildEvaluationReferenceSection(skillId);
        } catch (Exception e) {
            log.warn("Loading of the reference baseline for the assessment failed, downgrade to no reference: skillId={}, error={}", skillId, e.getMessage());
            return "";
        }
    }

    private String buildReferenceSectionInternal(SkillDTO skill,
                                                 Predicate<SkillCategoryDTO> categoryFilter,
                                                 int maxChars) {
        StringBuilder sb = new StringBuilder();

        for (SkillCategoryDTO category : skill.categories()) {
            if (!categoryFilter.test(category)) {
                continue;
            }
            if (category.ref() == null || category.ref().isBlank()) {
                continue;
            }

            // Ref in bartom mode requires original skillId puzzle paths
            String effectiveSkillId = skill.id();
            if (CUSTOM_SKILL_ID.equals(skill.id()) && !category.shared() && category.ref() != null) {
                RefMapping mapping = categoryRefIndex.get(category.key());
                if (mapping != null) {
                    effectiveSkillId = mapping.sourceSkillId();
                }
            }
            String referenceContent = loadReferenceContent(effectiveSkillId, category.ref(), category.shared());
            if (referenceContent.isBlank()) {
                continue;
            }

            if (!sb.isEmpty()) {
                sb.append("\n\n");
            }
            sb.append("### ").append(category.label()).append(" (").append(category.key()).append(")\n");
            sb.append(referenceContent);

            if (sb.length() >= maxChars) {
                sb.setLength(maxChars);
                sb.append("\n...(references intercepted)");
                break;
            }
        }

        return sb.isEmpty() ? "No references configured." : sb.toString();
    }

    private String loadClasspathPrompt(String path) throws IOException {
        Resource resource = resourceLoader.getResource(path);
        return resource.getContentAsString(StandardCharsets.UTF_8);
    }

    private InterviewSkillProperties.SkillDefinition parseSkillDefinition(String skillId, Resource resource, Yaml yaml) {
        try {
            String markdown = resource.getContentAsString(StandardCharsets.UTF_8);
            Matcher matcher = FRONT_MATTER_PATTERN.matcher(markdown);
            if (!matcher.matches()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Skyl file format error (lack front matter): " + resource.getDescription());
            }

            String frontMatter = matcher.group(1);
            String body = matcher.group(2) != null ? matcher.group(2).trim() : "";

            InterviewSkillProperties.SkillFrontMatterDefinition frontMatterDef =
                yaml.loadAs(frontMatter, InterviewSkillProperties.SkillFrontMatterDefinition.class);

            InterviewSkillProperties.SkillDefinition definition = new InterviewSkillProperties.SkillDefinition();
            if (frontMatterDef != null) {
                definition.setName(frontMatterDef.getName());
                definition.setDescription(frontMatterDef.getDescription());
            }
            if (!body.isBlank()) {
                definition.setPersona(body);
            }

            InterviewSkillProperties.SkillMetaDefinition metaDef = loadSkillMetaDefinition(skillId, yaml);
            if (metaDef != null) {
                definition.setDisplayName(metaDef.getDisplayName());
                definition.setDisplay(metaDef.getDisplay());
                definition.setCategories(metaDef.getCategories());
            }

            if (definition.getCategories() == null) {
                definition.setCategories(List.of());
            }
            return definition;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR,
                "Reading Skyl file failed: " + resource.getDescription());
        }
    }

    private InterviewSkillProperties.SkillMetaDefinition loadSkillMetaDefinition(String skillId, Yaml yaml) {
        String location = "classpath:skills/" + skillId + "/" + SKILL_META_FILE;
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            log.warn("Scill meta file does not exist, default configuration: skillId={}, location={}", skillId, location);
            return null;
        }

        try {
            String content = resource.getContentAsString(StandardCharsets.UTF_8);
            InterviewSkillProperties.SkillMetaDefinition meta = yaml.loadAs(content, InterviewSkillProperties.SkillMetaDefinition.class);
            return meta != null ? meta : new InterviewSkillProperties.SkillMetaDefinition();
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Reading skill meta file failed: " + location);
        }
    }

    private String extractSkillId(Resource resource) {
        try {
            String normalized = resource.getURL().toString().replace('\\', '/');
            Matcher matcher = SKILL_ID_PATTERN.matcher(normalized);
            if (matcher.matches()) {
                return matcher.group(1);
            }
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    private String loadReferenceContent(String skillId, String referenceFile, boolean shared) {
        if (!isSafeReferencePath(referenceFile)) {
            log.warn("Ignore unsafe reference path: skillId={}, ref={}", skillId, referenceFile);
            return "";
        }

        List<String> candidateLocations = resolveReferenceLocations(skillId, referenceFile, shared);
        for (String location : candidateLocations) {
            String content = referenceCache.computeIfAbsent(location, this::readReferenceContent);
            if (!content.isBlank()) {
                return content;
            }
        }

        log.warn("No reference: skillId={}, ref={}, shared={}, locations={}",
            skillId, referenceFile, shared, candidateLocations);
        return "";
    }

    private List<String> resolveReferenceLocations(String skillId, String referenceFile, boolean shared) {
        LinkedHashSet<String> locations = new LinkedHashSet<>();
        if (shared) {
            locations.add(buildSharedReferenceLocation(referenceFile));
        }

        addSkillReferenceLocations(locations, skillId, referenceFile);

        if (!shared) {
            locations.add(buildSharedReferenceLocation(referenceFile));
        }

        if (CUSTOM_SKILL_ID.equals(skillId) || shared) {
            for (String presetSkillId : presetRegistry.keySet()) {
                addSkillReferenceLocations(locations, presetSkillId, referenceFile);
            }
        }

        return List.copyOf(locations);
    }

    private void addSkillReferenceLocations(LinkedHashSet<String> locations, String skillId, String referenceFile) {
        if (skillId == null || skillId.isBlank() || CUSTOM_SKILL_ID.equals(skillId)) {
            return;
        }
        locations.add("classpath:skills/" + skillId + "/references/" + referenceFile);
        locations.add("classpath:skills/" + skillId + "/" + referenceFile);
    }

    private String buildSharedReferenceLocation(String referenceFile) {
        return "classpath:skills/_shared/references/" + referenceFile;
    }

    private String readReferenceContent(String location) {
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            return "";
        }

        try {
            String content = resource.getContentAsString(StandardCharsets.UTF_8).trim();
            if (content.length() > MAX_SINGLE_REFERENCE_CHARS) {
                return content.substring(0, MAX_SINGLE_REFERENCE_CHARS) + "\n... (single file is blocked)";
            }
            return content;
        } catch (IOException e) {
            log.warn("Reading reference failed: location={}", location, e);
            return "";
        }
    }

    private boolean isSafeReferencePath(String referenceFile) {
        return !referenceFile.contains("..")
            && !referenceFile.startsWith("/")
            && !referenceFile.startsWith("\\")
            && referenceFile.matches("[a-zA-Z0-9._/-]+");
    }

    /**
     * Cleaning category key: Cut length, illegal characters are replaced with underlined characters, recapitulated.
     * The initial character must be a letter, otherwise the prefix "CAT_" should be added.
     */
    private String sanitizeCategoryKey(String key) {
        if (key == null || key.isBlank()) {
            return "UNKNOWN";
        }
        String trimmed = key.trim();
        if (trimmed.length() > MAX_CATEGORY_KEY_LENGTH) {
            trimmed = trimmed.substring(0, MAX_CATEGORY_KEY_LENGTH);
        }
        String upper = trimmed.toUpperCase().replaceAll("[^A-Z0-9_]", "_");
        if (upper.isEmpty()) {
            return "UNKNOWN";
        }
        // Ensure that the initial character is a letter (matching category key naming specification)
        if (!Character.isLetter(upper.charAt(0))) {
            upper = "CAT_" + upper;
        }
        return upper;
    }

    /**
     * Cleans up category label: Cuts length, removes line breaks.
     */
    private String sanitizeCategoryLabel(String label) {
        if (label == null || label.isBlank()) {
            return "Unnamed";
        }
        String trimmed = label.trim().replaceAll("[\\r\\n]+", " ");
        if (trimmed.length() > MAX_CATEGORY_LABEL_LENGTH) {
            trimmed = trimmed.substring(0, MAX_CATEGORY_LABEL_LENGTH);
        }
        return trimmed;
    }

    private SkillDTO toSkillDTO(String id, InterviewSkillProperties.SkillDefinition def) {
        String skillDisplayName = (def.getDisplayName() != null && !def.getDisplayName().isBlank())
            ? def.getDisplayName()
            : def.getName();

        InterviewSkillProperties.DisplayDef disp = def.getDisplay();
        DisplayDTO displayDTO = disp != null
            ? new DisplayDTO(disp.getIcon(), disp.getGradient(), disp.getIconBg(), disp.getIconColor())
            : null;

        List<SkillCategoryDTO> categories = def.getCategories() == null
            ? List.of()
            : def.getCategories().stream()
                .map(c -> new SkillCategoryDTO(
                    c.getKey(),
                    c.getLabel(),
                    c.getPriority(),
                    c.getRef(),
                    Boolean.TRUE.equals(c.getShared())
                ))
                .toList();

        return new SkillDTO(
            id,
            skillDisplayName,
            def.getDescription(),
            categories,
            true,
            null,
            def.getPersona(),
            displayDTO
        );
    }

    public record SkillDTO(String id, String name, String description,
                           List<SkillCategoryDTO> categories,
                           boolean isPreset, String sourceJd, String persona, DisplayDTO display) {}

    public record DisplayDTO(String icon, String gradient, String iconBg, String iconColor) {}

    /**
     * Preset Scill Class (reservable binding information)
     */
    public record SkillCategoryDTO(String key, String label, String priority, String ref, boolean shared) {}

    /**
     * JD parsing return classification (ref/ share information matching LLM, which will be corrected by local categoryRefIndex)
     */
    public record CategoryDTO(String key, String label, String priority,
                               String ref, Boolean shared) {}

    private record CategoryListDTO(List<CategoryDTO> categories) {}
}
