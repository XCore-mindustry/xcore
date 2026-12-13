package org.xcore.plugin.permission;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Stand-ins for {@link TargetHierarchy} in tests of what lies behind the check. */
public final class TargetHierarchyFixture {
    private TargetHierarchyFixture() {
    }

    /** Everyone may act on everyone. */
    public static TargetHierarchy none() {
        var hierarchy = mock(TargetHierarchy.class);
        when(hierarchy.outranks(any(), any())).thenReturn(true);
        when(hierarchy.mayTarget(any(), any())).thenReturn(true);
        doAnswer(call -> { call.<Runnable>getArgument(2).run(); return null; })
                .when(hierarchy).whenAllowed(any(), any(String.class), any(), any());
        doAnswer(call -> { call.<Runnable>getArgument(3).run(); return null; })
                .when(hierarchy).whenAllowed(any(), any(String.class), any(), any(), any());
        doAnswer(call -> { call.<Runnable>getArgument(3).run(); return null; })
                .when(hierarchy).whenAllowed(any(), any(java.util.concurrent.Callable.class), any(), any(), any());
        return hierarchy;
    }
}
