import { ChangeDetectionStrategy, Component, computed, effect, inject, input, untracked } from "@angular/core";
import { IonicModule, IonIcon } from "@ionic/angular";
import { v4 as uuidv4 } from "uuid";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { Edge, Service } from "src/app/shared/shared";
import { TutorialTargetId } from "src/app/shared/tour/tutorial-target-id";
import { ChannelAddress } from "src/app/shared/type/channeladdress";
import { NavigationService } from "../../navigation/service/navigation.service";
import { DataService } from "../../shared/dataservice";
type Colors = `--ion-color-${"warning" | "success" | "danger"}`;

type CssFontSizeKeyword =
    | "xx-small"
    | "x-small"
    | "small"
    | "medium"
    | "large"
    | "x-large"
    | "xx-large"
    | "xxx-large"
    | "smaller"
    | "larger"
    | "inherit"
    | "initial"
    | "revert"
    | "revert-layer"
    | "unset";

type CssLengthUnit =
    "px" | "rem" | "em" | "%" | "pt" | "ch" | "ex" | "vw" | "vh" | "vmin" | "vmax" | "cm" | "mm" | "in" | "pc" | "q";

export type CssFontSize = CssFontSizeKeyword | `${number}${CssLengthUnit}` | `var(--${string})`;

@Component({
    selector: SystemStatusComponent.SELECTOR,
    templateUrl: "./system-status.component.html",
    standalone: true,
    imports: [IonicModule],
    changeDetection: ChangeDetectionStrategy.OnPush,
    providers: [{ provide: DataService, useClass: LiveDataService }],
    host: {
        "data-tutorial-id": TutorialTargetId.SYSTEM_STATUS,
    },
})
export class SystemStatusComponent {
    public static readonly SUM_STATE_CHANNEL = new ChannelAddress("_sum", "State");

    private static readonly SELECTOR = "oe-system-status";

    public readonly edgeInput = input<Edge | null>(null);
    public readonly fontSize = input<CssFontSize>("xxx-large");

    private readonly liveDataService = inject(DataService);
    private readonly navigationService = inject(NavigationService);
    private readonly service = inject(Service);

    private readonly icon = computed<{ color: IonIcon["color"]; name: IonIcon["name"]; style: Colors } | null>(() => {
        const edge = this.edgeInput() ?? this.service.currentEdge();
        if (edge == null) {
            return null;
        }
        const channelValue: number | null =
            this.liveDataService.currentValue().allComponents?.[SystemStatusComponent.SUM_STATE_CHANNEL.toString()] ??
            null;
        return this.getSumStateFromChannelValue(channelValue, edge);
    });

    constructor() {
        effect((onCleanup) => {
            const edge = this.edgeInput() ?? this.service.currentEdge();
            if (edge == null) {
                return;
            }

            untracked(() => {
                this.liveDataService.subscribeChannels([SystemStatusComponent.SUM_STATE_CHANNEL], edge, uuidv4());
            });

            onCleanup(() => {
                this.liveDataService.unsubscribeFromChannels([SystemStatusComponent.SUM_STATE_CHANNEL]);
            });
        });
    }

    private getSumStateFromChannelValue(
        channelValue: number | null,
        edge: Edge,
    ): { color: IonIcon["color"]; name: IonIcon["name"]; style: Colors } | null {
        switch (channelValue) {
            case 0: {
                return { color: "success", name: "oe-checkmark", style: "--ion-color-success" };
            }
            case 1: {
                return {
                    color: "success",
                    name: edge.roleIsAtLeast("admin") ? "oe-info" : "oe-checkmark",
                    style: "--ion-color-success",
                };
            }
            case 2: {
                return { color: "warning", name: "oe-warning", style: "--ion-color-warning" };
            }
            case 3: {
                return { color: "danger", name: "oe-error", style: "--ion-color-danger" };
            }
            default: {
                return null;
            }
        }
    }
}
