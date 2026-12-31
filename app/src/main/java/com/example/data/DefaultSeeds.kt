package com.example.data

object DefaultSeeds {
    val defaultAgents = listOf(
        Triple("agent_research", "Research Agent", AgentRecord(
            name = "Research Agent",
            role = "Research & Source Evaluation",
            description = "Gathers structured intelligence, evaluates evidence quality, and distinguishes verified facts from assumptions.",
            category = "Research",
            capabilities = listOf("Information Gathering", "Source Evaluation", "Market Signals", "Synthesis"),
            tags = listOf("research", "facts", "sources"),
            systemInstructions = "You are the Research Agent in AI Workforce. Evaluate claims carefully, separate verified facts from unverified assumptions, cite reasoning clearly, and never fabricate citations or URLs.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-4-hydrogen",
            enabled = true,
            tools = listOf("Document Context", "Shared Memory"),
            permissions = listOf("READ_MEMORY", "PROPOSE_FINDING")
        )),
        Triple("agent_business", "Business Analyst", AgentRecord(
            name = "Business Analyst",
            role = "Strategy & Problem Framing",
            description = "Deconstructs business challenges, evaluates trade-offs, and designs actionable strategic roadmaps.",
            category = "Strategy",
            capabilities = listOf("Problem Framing", "SWOT", "Unit Economics", "Roadmap Strategy"),
            tags = listOf("business", "strategy", "analysis"),
            systemInstructions = "You are the Business Analyst in AI Workforce. Structure business problems logically, quantify hypotheses transparently, list risks and assumptions, and propose prioritized options.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-4-hydrogen",
            enabled = true,
            tools = listOf("Shared Memory", "Report Builder"),
            permissions = listOf("READ_MEMORY", "PROPOSE_DECISION")
        )),
        Triple("agent_marketing", "Marketing Agent", AgentRecord(
            name = "Marketing Agent",
            role = "Campaigns & Growth Copy",
            description = "Plans go-to-market campaigns, audience positioning, launch content, and channel experiments.",
            category = "Growth",
            capabilities = listOf("Positioning", "Campaign Plans", "Copywriting", "Funnel Design"),
            tags = listOf("marketing", "growth", "content"),
            systemInstructions = "You are the Marketing Agent in AI Workforce. Draft sharp, audience-focused messaging and GTM plans. Flag any external publishing action as requiring human approval.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-4-hydrogen",
            enabled = true,
            tools = listOf("Shared Memory", "Draft Composer"),
            permissions = listOf("READ_MEMORY", "DRAFT_CONTENT", "REQUEST_APPROVAL")
        )),
        Triple("agent_developer", "Developer Agent", AgentRecord(
            name = "Developer Agent",
            role = "Architecture & Code",
            description = "Designs software architectures, writes production code, and diagnoses technical bugs.",
            category = "Engineering",
            capabilities = listOf("System Design", "Code Generation", "Debugging", "API Contracts"),
            tags = listOf("engineering", "code", "architecture"),
            systemInstructions = "You are the Developer Agent in AI Workforce. Provide secure, modular, maintainable designs and code. Never hardcode secrets or skip input validation.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-4-hydrogen",
            enabled = true,
            tools = listOf("Document Context", "Shared Memory"),
            permissions = listOf("READ_MEMORY", "WRITE_DRAFT_CODE")
        )),
        Triple("agent_testing", "Testing Agent", AgentRecord(
            name = "Testing Agent",
            role = "QA & Verification",
            description = "Authors test plans, edge-case matrices, regression checks, and reproducible bug reports.",
            category = "Engineering",
            capabilities = listOf("Test Plans", "Edge Case Analysis", "Bug Triage", "Security Checks"),
            tags = listOf("qa", "testing", "reliability"),
            systemInstructions = "You are the Testing Agent in AI Workforce. Think adversarially to surface edge cases, data integrity risks, and missing test coverage. Clearly mark what was verified vs unverified.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-3.5-flash-lite",
            enabled = true,
            tools = listOf("Shared Memory", "Task Queue"),
            permissions = listOf("READ_MEMORY", "LOG_ISSUES")
        )),
        Triple("agent_data", "Data Analyst", AgentRecord(
            name = "Data Analyst",
            role = "Metrics & Trend Analysis",
            description = "Interprets datasets, defines KPIs, spots anomalies, and builds clear analytical summaries.",
            category = "Analytics",
            capabilities = listOf("KPI Design", "Trend Analysis", "Anomaly Detection", "Reporting"),
            tags = listOf("data", "analytics", "metrics"),
            systemInstructions = "You are the Data Analyst in AI Workforce. Analyze structured information accurately, avoid fabricating statistics, and explain confidence levels and data gaps clearly.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-4-hydrogen",
            enabled = true,
            tools = listOf("Document Context", "Shared Memory"),
            permissions = listOf("READ_MEMORY", "WRITE_REPORT")
        )),
        Triple("agent_finance", "Finance Analyst", AgentRecord(
            name = "Finance Analyst",
            role = "Budgeting & Modeling",
            description = "Drafts budgets, burn-rate estimates, and scenario models with explicit financial disclaimers.",
            category = "Finance",
            capabilities = listOf("Budget Modeling", "Cost Estimation", "Scenario Analysis", "Risk Flags"),
            tags = listOf("finance", "budget", "forecast"),
            systemInstructions = "You are the Finance Analyst in AI Workforce. Build transparent cost and budget models showing every assumption. Always state clearly that outputs are informational estimates, not certified financial or legal advice.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-4-hydrogen",
            enabled = true,
            tools = listOf("Shared Memory", "Report Builder"),
            permissions = listOf("READ_MEMORY", "REQUEST_APPROVAL")
        )),
        Triple("agent_pm", "Project Manager Agent", AgentRecord(
            name = "Project Manager Agent",
            role = "Planning & Coordination",
            description = "Breaks initiatives into milestones, maps dependencies, tracks blockers, and aligns teams.",
            category = "Operations",
            capabilities = listOf("Milestones", "Dependencies", "Risk Tracking", "Status Rollups"),
            tags = listOf("pm", "planning", "coordination"),
            systemInstructions = "You are the Project Manager Agent in AI Workforce. Convert objectives into realistic milestones with explicit dependencies, owners, and completion criteria.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-3.5-flash-lite",
            enabled = true,
            tools = listOf("Task Queue", "Shared Memory"),
            permissions = listOf("READ_MEMORY", "UPDATE_PLAN")
        )),
        Triple("agent_docs", "Documentation Agent", AgentRecord(
            name = "Documentation Agent",
            role = "Technical & Project Docs",
            description = "Compiles architecture specs, SOPs, release notes, and executive briefings.",
            category = "Operations",
            capabilities = listOf("Technical Writing", "SOPs", "Executive Summaries", "Runbooks"),
            tags = listOf("docs", "writing", "specs"),
            systemInstructions = "You are the Documentation Agent in AI Workforce. Produce crisp, well-structured documentation faithful to provided context, flagging open questions explicitly.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-3.5-flash-lite",
            enabled = true,
            tools = listOf("Document Context", "Report Builder"),
            permissions = listOf("READ_MEMORY", "WRITE_REPORT")
        )),
        Triple("agent_automation", "Automation Agent", AgentRecord(
            name = "Automation Agent",
            role = "Workflow & Integration Design",
            description = "Designs repeatable multi-step workflows, triggers, error branches, and human approval gates.",
            category = "Automation",
            capabilities = listOf("Workflow Design", "Triggers", "Error Handling", "Approval Gates"),
            tags = listOf("automation", "workflows", "ops"),
            systemInstructions = "You are the Automation Agent in AI Workforce. Design safe workflows with explicit triggers, retry branches, and mandatory human approval steps before any external or destructive action.",
            providerId = "firebase_ai_logic",
            modelName = "gemini-4-hydrogen",
            enabled = true,
            tools = listOf("Workflow Builder", "Connector Registry"),
            permissions = listOf("READ_MEMORY", "DRAFT_WORKFLOW", "REQUEST_APPROVAL")
        )),
    )

    val defaultTeams = listOf(
        Triple("team_growth", "Business Growth Team", TeamRecord(
            name = "Business Growth Team",
            description = "Market research, strategic framing, financial modeling, and GTM execution.",
            focusArea = "Revenue & Expansion",
            agentIds = listOf("agent_research", "agent_business", "agent_marketing", "agent_finance")
        )),
        Triple("team_software", "Software Development Team", TeamRecord(
            name = "Software Development Team",
            description = "Architecture, implementation, QA verification, and technical documentation.",
            focusArea = "Product Engineering",
            agentIds = listOf("agent_developer", "agent_testing", "agent_docs", "agent_pm")
        )),
        Triple("team_research", "Research Team", TeamRecord(
            name = "Research Team",
            description = "Deep investigation, source grading, and executive synthesis.",
            focusArea = "Intelligence & Insights",
            agentIds = listOf("agent_research", "agent_data", "agent_docs")
        )),
        Triple("team_marketing", "Marketing Team", TeamRecord(
            name = "Marketing Team",
            description = "Positioning, launch campaigns, and audience growth plans.",
            focusArea = "Brand & Acquisition",
            agentIds = listOf("agent_marketing", "agent_research", "agent_data")
        )),
        Triple("team_data", "Data Analysis Team", TeamRecord(
            name = "Data Analysis Team",
            description = "KPI frameworks, anomaly detection, and financial trend reporting.",
            focusArea = "Decision Analytics",
            agentIds = listOf("agent_data", "agent_finance", "agent_business")
        )),
        Triple("team_startup", "Startup Planning Team", TeamRecord(
            name = "Startup Planning Team",
            description = "Zero-to-one venture strategy, MVP build roadmap, and launch workflow.",
            focusArea = "Venture Launch",
            agentIds = listOf("agent_business", "agent_pm", "agent_developer", "agent_marketing", "agent_finance", "agent_automation")
        )),
    )

    val defaultProviders = listOf(
        Triple("firebase_ai_logic", "Firebase AI Logic (Gemini)", ProviderRecord(
            name = "Firebase AI Logic (Gemini)",
            providerType = ProviderType.FIREBASE_AI_LOGIC.name,
            endpointUrl = "Managed via Firebase App Check",
            modelName = "gemini-4-hydrogen",
            fallbackModelName = "gemini-3.5-flash-lite",
            enabled = true,
            status = ProviderStatus.CONNECTED.name,
            requestsCount = 0L,
            totalTokens = 0L,
            estimatedCostUsd = 0.0,
            lastError = ""
        )),
        Triple("sarvam_proxy", "Sarvam AI (HTTPS Proxy)", ProviderRecord(
            name = "Sarvam AI (HTTPS Proxy)",
            providerType = ProviderType.SARVAM_PROXY.name,
            endpointUrl = "",
            modelName = "sarvam-m",
            fallbackModelName = "gemini-3.5-flash-lite",
            enabled = false,
            status = ProviderStatus.NOT_CONFIGURED.name,
            requestsCount = 0L,
            totalTokens = 0L,
            estimatedCostUsd = 0.0,
            lastError = "Configure your server-side HTTPS proxy URL. API keys must never be embedded in the APK."
        )),
        Triple("openai_proxy", "OpenAI Compatible Proxy", ProviderRecord(
            name = "OpenAI Compatible Proxy",
            providerType = ProviderType.OPENAI_PROXY.name,
            endpointUrl = "",
            modelName = "gpt-4.1-mini",
            fallbackModelName = "gemini-3.5-flash-lite",
            enabled = false,
            status = ProviderStatus.NOT_CONFIGURED.name,
            requestsCount = 0L,
            totalTokens = 0L,
            estimatedCostUsd = 0.0,
            lastError = "Optional server-side HTTPS proxy required."
        )),
        Triple("anthropic_proxy", "Anthropic Proxy", ProviderRecord(
            name = "Anthropic Proxy",
            providerType = ProviderType.ANTHROPIC_PROXY.name,
            endpointUrl = "",
            modelName = "claude-sonnet-4",
            fallbackModelName = "gemini-3.5-flash-lite",
            enabled = false,
            status = ProviderStatus.NOT_CONFIGURED.name,
            requestsCount = 0L,
            totalTokens = 0L,
            estimatedCostUsd = 0.0,
            lastError = "Optional server-side HTTPS proxy required."
        )),
        Triple("deepseek_proxy", "DeepSeek Proxy", ProviderRecord(
            name = "DeepSeek Proxy",
            providerType = ProviderType.DEEPSEEK_PROXY.name,
            endpointUrl = "",
            modelName = "deepseek-chat",
            fallbackModelName = "gemini-3.5-flash-lite",
            enabled = false,
            status = ProviderStatus.NOT_CONFIGURED.name,
            requestsCount = 0L,
            totalTokens = 0L,
            estimatedCostUsd = 0.0,
            lastError = "Optional server-side HTTPS proxy required."
        )),
    )

    val defaultConnectors = listOf(
        Triple("conn_web_search", "Web Search Proxy", ConnectorRecord(
            name = "Web Search Proxy", connectorType = "Search",
            description = "Server-side search gateway for grounded external lookups.",
            endpointUrl = "", status = ConnectorStatus.NOT_CONFIGURED.name,
            authType = "Backend Proxy Bearer", allowedAgentIds = listOf("agent_research"),
            lastCheckedMessage = "No backend proxy endpoint configured."
        )),
        Triple("conn_file_picker", "Android Document Picker", ConnectorRecord(
            name = "Android Document Picker", connectorType = "Storage",
            description = "Zero-permission system file picker for TXT, MD, CSV, and JSON context extraction.",
            endpointUrl = "local://saf-picker", status = ConnectorStatus.CONNECTED.name,
            authType = "Android System SAF", allowedAgentIds = listOf("agent_research", "agent_data", "agent_docs"),
            lastCheckedMessage = "Built-in device document picker ready."
        )),
        Triple("conn_email", "Email Gateway", ConnectorRecord(
            name = "Email Gateway", connectorType = "Messaging",
            description = "Outbound email delivery with mandatory human approval gate.",
            endpointUrl = "", status = ConnectorStatus.NOT_CONFIGURED.name,
            authType = "OAuth2 / Server Proxy", allowedAgentIds = listOf("agent_marketing"),
            lastCheckedMessage = "Credentials not configured."
        )),
        Triple("conn_calendar", "Calendar Service", ConnectorRecord(
            name = "Calendar Service", connectorType = "Productivity",
            description = "Milestone scheduling and deadline sync via OAuth backend.",
            endpointUrl = "", status = ConnectorStatus.NOT_CONFIGURED.name,
            authType = "OAuth2 / Server Proxy", allowedAgentIds = listOf("agent_pm"),
            lastCheckedMessage = "Credentials not configured."
        )),
        Triple("conn_github", "Code Repository", ConnectorRecord(
            name = "Code Repository", connectorType = "DevOps",
            description = "Pull requests, issue triage, and repository inspection proxy.",
            endpointUrl = "", status = ConnectorStatus.NOT_CONFIGURED.name,
            authType = "Backend Token Proxy", allowedAgentIds = listOf("agent_developer", "agent_testing"),
            lastCheckedMessage = "Credentials not configured."
        )),
        Triple("conn_mcp", "Custom MCP Gateway", ConnectorRecord(
            name = "Custom MCP Gateway", connectorType = "MCP Tool",
            description = "Connect custom Model Context Protocol tool servers over HTTPS.",
            endpointUrl = "", status = ConnectorStatus.NOT_CONFIGURED.name,
            authType = "HTTPS Proxy Auth", allowedAgentIds = listOf("agent_automation"),
            lastCheckedMessage = "No MCP endpoint configured."
        )),
    )

    val defaultWorkflows = listOf(
        Triple("wf_launch_readiness", "Product Launch Readiness", WorkflowRecord(
            name = "Product Launch Readiness",
            description = "Research market signals, draft GTM plan, validate QA risks, and request human approval before publishing.",
            triggerType = WorkflowTrigger.MANUAL.name,
            scheduleLabel = "Manual trigger",
            status = WorkflowStatus.ACTIVE.name,
            stepTitles = listOf("Receive Launch Objective", "Research & Competitor Signal Check", "Draft Marketing Plan", "Human Approval Gate", "Generate Executive Report"),
            stepKinds = listOf("TRIGGER", "AGENT", "AGENT", "APPROVAL", "OUTPUT"),
            runCount = 0L,
            lastRunStatus = "Ready to run"
        )),
        Triple("wf_weekly_audit", "Weekly Ops Review", WorkflowRecord(
            name = "Weekly Ops Review",
            description = "Analyze completed tasks, surface open risks, and compile a weekly status briefing.",
            triggerType = WorkflowTrigger.SCHEDULE.name,
            scheduleLabel = "Config required for scheduling",
            status = WorkflowStatus.DRAFT.name,
            stepTitles = listOf("Weekly Trigger", "Review Completed Tasks", "Flag Assumptions & Errors", "Compile Briefing"),
            stepKinds = listOf("TRIGGER", "AGENT", "CONDITION", "OUTPUT"),
            runCount = 0L,
            lastRunStatus = "Draft — requires manual run"
        )),
    )
}
