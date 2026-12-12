package org.ikasan.rest.module.dto;

import java.io.Serializable;

public class FlowDto implements Serializable
{
    private String name;
    private String state;

    /** When the flow entered its state, in milliseconds since the epoch, or null when the flow does not record it. */
    private Long stateChangeTimestamp;

    protected FlowDto()
    {}

    public FlowDto(String name, String state)
    {
        this(name, state, null);
    }

    public FlowDto(String name, String state, Long stateChangeTimestamp)
    {
        this.name = name;
        this.state = state;
        this.stateChangeTimestamp = stateChangeTimestamp;
    }

    public String getName()
    {
        return name;
    }

    public String getState()
    {
        return state;
    }

    public Long getStateChangeTimestamp()
    {
        return stateChangeTimestamp;
    }
}
