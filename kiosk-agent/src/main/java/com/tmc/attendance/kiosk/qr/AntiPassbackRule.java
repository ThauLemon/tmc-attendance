package com.tmc.attendance.kiosk.qr;

import com.tmc.attendance.contracts.Direction;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Anti-passback: đang IN thì không IN tiếp được, đang OUT thì không OUT tiếp được. */
@Component
@Order(30)
public class AntiPassbackRule implements QrValidationRule {

    private final IPresenceTracker presence;

    public AntiPassbackRule(IPresenceTracker presence) {
        this.presence = presence;
    }

    @Override
    public Optional<String> check(QrScanContext ctx) {
        Optional<Direction> last = presence.lastDirection(ctx.device().employeeId());
        if (last.isPresent() && last.get() == ctx.direction()) {
            return Optional.of(ctx.direction() == Direction.IN
                    ? "Anti-passback: nhân viên đang ở trong, chưa quét ra"
                    : "Anti-passback: nhân viên đang ở ngoài, chưa quét vào");
        }
        return Optional.empty();
    }
}
