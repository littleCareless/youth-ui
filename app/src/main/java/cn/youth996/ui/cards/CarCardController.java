/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.cards;

import android.content.Context;

import cn.youth996.ui.vehicle.control.VehicleController;

/**
 * 控车卡片点击分发（UI 层）：只把卡片意图转给车控层，
 * 并在成功后乐观更新图标状态。取反/档位/能力校验都在 VehicleController。
 */
public final class CarCardController {

    public interface Callback {
        void onResult(boolean success, String message);
    }

    private CarCardController() {
    }

    public static void perform(Context context, CarCard card, Callback callback) {
        VehicleController controller = VehicleController.get(context);
        switch (card.kind) {
            case DOOR_LOCK:
                controller.readSignal(context, card.signal, (success, value, message) -> {
                    if (!success) {
                        callback.onResult(false, message);
                        return;
                    }
                    boolean targetLocked = value != 1;
                    controller.setDoorLocked(context, targetLocked, (ok, msg) -> {
                        if (ok) {
                            CarCardState.setDoorLocked(targetLocked);
                        }
                        callback.onResult(ok, msg);
                    });
                });
                break;
            case TRUNK:
                controller.readSignal(context, card.signal, (success, value, message) -> {
                    if (!success) {
                        callback.onResult(false, message);
                        return;
                    }
                    boolean open = value <= 0;
                    controller.setTrunkOpen(context, open, (ok, msg) -> {
                        if (ok) {
                            CarCardState.setActive(card.id, open, 8000L);
                        }
                        callback.onResult(ok, msg);
                    });
                });
                break;
            case LEVEL:
                controller.cycleLevelSignal(context, card.signal, (ok, msg) -> {
                    if (ok) {
                        // 乐观推进一档，随后统一回读校正
                        int max = controller.profile().seatLevelMax;
                        int next = CarCardState.levelOf(card) >= max
                                ? 0 : CarCardState.levelOf(card) + 1;
                        CarCardState.setLevel(card.id, next);
                        CarCardState.setActive(card.id, next > 0);
                    }
                    callback.onResult(ok, msg);
                });
                break;
            case TOGGLE:
            default:
                controller.toggleSignal(context, card.signal, (ok, msg) -> {
                    if (ok) {
                        CarCardState.setActive(card.id, !CarCardState.isActive(card));
                    }
                    callback.onResult(ok, msg);
                });
                break;
        }
    }
}
