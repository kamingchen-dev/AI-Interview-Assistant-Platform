# AI Agent Develops Interview Reference

## I. THE BASIC OF AGENT

### Agent Definition and Core Architecture
- Agent = LLM + Planning + Memory + Tools
- Agent Loop: Perceived - >Reason - > Act - > Observation
- End of term: Completion of task, maximum number of steps, user interruption, error smelting

### Agent vs Traditional Programming vs workflow
- Decision-makers difference: Agent decides next step by AI, workflow driven by predefined paths
- Applying scenario judgement: deterministic task for workflow, open task for Agent

### Agent Model
- ReAct: Thought-Action-Observation loop, with reasoning executed
- Plan-and-Execute: global steps first planned and then implemented progressively
- Reflection: Self Reflection / Self-Ref-Refine / CRITIC

### Multiple Agent Systems
- Orchestrator-Subagent: main mode, organizer assign tasks
- Peer-to-Peer: Parity model, Equality collaboration between Agent
- A2A (Agent-to-Agent) communications protocol

### Security
- Prompt Injection Type of Attack and Defence (EXPO sandbox, cognitive isolation, decision-making machine)
- Agent Border Design for Competence (Minimum Competence)
- Sensitive operational approval mechanism

---

## II. LLM call

### Token and Context Window
- Token is the basic unit of charge and performance (non-character)
- Context window = System Promt + User Prompt + History + RAG + Tool Definition + Output
- Token Budget: window > = input_tokens + max_output_tokens
- Prompt Caching: static content prefix, dynamic content after

### Sample parameters
- Temperature: Control randomity (low = certainty, high = creativity)
- Top-p (sampling) and Top-k: Downsizing the Word Pool
- Prece/Frequency Penalty: Retarding repetition
- Parameters limit for the reasoning model (o1/o3)

### Function Calling
- JSON Schema Definition Tool Interface
- Tool particle size design: atomic operation vs group operation
- Parallel Tool Calling
- Error processing: retry and downgrade policy when a tool is called failed

### Structured and Fluid Output
- JSON Mode vs Structured Output (Schema Constraint)
- SSE (Server-Sent Events) mechanism and TTFT optimization
- Tool handling under the current scene

### Cost optimization
- Input/output Token price differential (2-5 times)
- Route strategy: small models for simple questions, large models for complex issues
- Cache policy: semantic cache, accurate match cache

---

## III. MCP Agreement

### MCP Positioning
- MCP = USB-C for AI, harmonized tool access standards
- MPCP vs Action Calling vs. Agency: MCP is the protocol standard, Action Calling is the LLM capability, Agent is the system concept
- Four-tier relationship: Foundation Calling - > Prompt - > MCP - > Skills (formulation)

### MCP Four Core Capabilities
- Resources: Read-only data sources | Tools: Executable | Propts: Templates for the word | Sampling: LLM Logic Commission

### Structure and Transfer
- Level 4: Host - >Cliet - >Server - > Data Source
- JSON-RPC 2.0 Communication protocol (lightweight, unrelated to transmission, easily debugled)
- stdio: local IPC; Streamable HTTP: remote/production (derelicted HTTP+SSE)

### Production practices
- Tool-like design, retreat strategy and P99 delayed target
- Context window management (big result cut, page break)
- Security considerations (entry check, rights control, audit log)

---

## IV. RAG Search Enhancement

### Rationale
- RAG = Information Search + LLM Generation
- Offline index (load, wash, block, Embedding, storage) + online search (Quest to Quantified, Similarity Search, Context Build, Generate)
- Core strengths: time-bound knowledge, reduced hallucinations, data security, domain fit

### Split with Ebeding
- Fixed length vs semantic partition vs Recursive partitions
- The weight of block size versus semantic integrity
- Custom vs field fine-tuning Embeding model selection

### Vector Search
- ANN: Use 5% recall rate loss for 100 times speed
- HNSW: < 10 million vectors, high recall, high RAM | IVFFLAT: 1000-100 million, memory friendly
- Distance measure: cosine similarities, internal volume, Euclid distance
- Mixed search: vector + BM25 + RRF integration (production best practices)

### Limitations and governance
- GIGO: Retrieval quality decision-generation quality
- Context window noise, TTFT increase, retrieve recall rate assessment

---

## V. CONTEXT OF PROJECTS

### Concept
- Agent = Model + Harness (all except for the model is Harness)
- Models determine the upper limit, Harness decides the lower limit.

### Six-Story Harness Architecture
1. L1 Information boundary: System Prompt, conditionality, role definition
2. L2 Tool system: Tool Register, Schema definition, permission control
3. L3 Implementation: Agent Loop, Conditional Branch, Parallel Implementation
4. L4 Memory and state: short-term, long-term memory, state sustainability
5. L5 Assessment and observability: quality assessment, link tracking, indicator monitoring
6. L6 Constraints and recovery: error processing, retest strategy, downgrade options

### Token Budget and Design Mode
- 40% Context-based utilization threshold (after sharp decline in quality)
- Context compression: summary, cropping, forgetting
- Progressive Disclosure: L1 Metadata Permanent + L2 Text as required + L3 Resource Separation
- Lost in the Middle

### Practice
- OpenAI: Mechanical restraints are superior to document constraints, entropy management
- Anthropic: GAN-Tour-Agent Structure, Context Resetting Policy
- Stripe:Minions System

---

## Interview with HF.

### Agent Foundation
- How do you prevent infinite loops in Agent Loop?
- ReAct and Plan-and-Execute, respectively?
- How do consistency be ensured in many Agent systems?

### LLM Call
- What about Token when he goes beyond the context window?
- What's the difference between Action Calling and writing tools directly in Prompt?
- How to lower the LLM call P99 delay?

### MCP Protocol
- MCP and direct use of funneling. What's the difference?
- What scenes are stdio and Streamable HTTP, respectively?
- How to design a production-level MPCP Server?

### RAG
- How is the block strategy chosen? What's the problem with the big or the small?
- Quantities and keywords search their respective strengths and weaknesses. Why do they need to be combined?
- The RAG system is hallucinating online. What's the line of scrutiny?

### Contextwork
- How do you deal with the agent when the context goes beyond the window?
- What are the principles of design for AGENTS.md/SKILL.md?
- Harness, which of the levels has the most impact on Agent quality? Why?
