package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;

import java.util.List;
import java.util.Map;

public interface VirtualWatchlistReadPort {
    List<MediaId> findMediaIds(UserId userId, VirtualWatchlistKind kind);

    Map<VirtualWatchlistKind, Integer> countByKind(UserId userId);
}
