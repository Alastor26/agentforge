package com.aistreaming.agentforge.agent;

/**
 * Base interface for all agents in the AgentForge platform.
 *
 * Every agent has a name, a description of its responsibility,
 * and executes work on a given context object.
 *
 * Agents must be stateless — all state lives in the pipeline stage and stream session.
 */
public interface Agent {

    /**
     * The agent's unique name used in logs and task assignments.
     */
    String getName();

    /**
     * Plain-language description of this agent's responsibility.
     */
    String getDescription();
}
