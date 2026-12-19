import { ChangeDetectionStrategy, Component, effect, inject, input, OnDestroy } from "@angular/core";
import { IonicModule, IonIcon, ModalController } from "@ionic/angular";
import { filter } from "rxjs";
import { v4 as uuidv4 } from "uuid";
import { LiveDataService } from "src/app/edge/live/livedataservice";
import { Edge, Service, Websocket } from "src/app/shared/shared";
import { TutorialTargetId } from "src/app/shared/tour/tutorial-target-id";
import { ChannelAddress } from "src/app/shared/type/channeladdress";
import { ObjectUtils } from "src/app/shared/utils/object/object-utils";
import { environment } from "src/environments";
import { NavigationService } from "../../navigation/service/navigation.service";
import { DataService } from "../../shared/dataservice";
import { StatusSingleComponent } from "../single/status.component";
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
    changeDetection: ChangeDetectionStrategy.Eager,
    providers: [{ provide: DataService, useClass: LiveDataService }],
    host: {
        "data-tutorial-id": TutorialTargetId.SYSTEM_STATUS,
    },
})
export class SystemStatusComponent implements OnDestroy {
    public static readonly SUM_STATE_CHANNEL = new ChannelAddress("_sum", "State");

    private static readonly SELECTOR = "oe-system-status";

    public environment = environment;

    public readonly edgeInput = input<Edge | undefined>(undefined);
    public readonly fontSize = input<CssFontSize>("xxx-large");
    protected icon: { color: IonIcon["color"]; name: IonIcon["name"]; style: Colors } | null = null;

    private edge: Edge = this.service.currentEdge();
    private subscribed = false;
    private liveDataService = inject(DataService);
    private readonly navigationService = inject(NavigationService);

    constructor(
        public service: Service,
        public modalCtrl: ModalController,
        private websocket: Websocket,
    ) {
        effect(() => {
            this.edge = this.edgeInput() ?? this.service.currentEdge();
            if (this.edge == null || this.subscribed) {
                return;
            }

            this.liveDataService.subscribeChannels([SystemStatusComponent.SUM_STATE_CHANNEL], this.edge, uuidv4());

            this.edge.currentData
                .pipe(
                    filter(
                        (currentData) => currentData !== null && !ObjectUtils.isObjectNullOrEmpty(currentData.channel),
                    ),
                )
                .subscribe((currentData) => {
                    const channelValue: number =
                        currentData.channel[SystemStatusComponent.SUM_STATE_CHANNEL.toString()];
                    this.setChannelValueToSumState(channelValue, this.edge);
                });

            this.subscribed = true;
        });
    }

    ngOnDestroy() {
        this.edge?.unsubscribeFromChannels(SystemStatusComponent.SELECTOR, this.websocket, [
            SystemStatusComponent.SUM_STATE_CHANNEL,
        ]);
    }

    async presentSingleStatusModal() {
        const modal = await this.modalCtrl.create({
            component: StatusSingleComponent,
            componentProps: { edgeInput: this.edgeInput() },
        });
        return await modal.present();
    }

    private setChannelValueToSumState(channelValue: number, edge: Edge) {
        switch (channelValue) {
            case 0: {
                this.icon = { color: "success", name: "oe-checkmark", style: "--ion-color-success" };
                break;
            }
            case 1: {
                this.icon = {
                    color: "success",
                    name: edge.roleIsAtLeast("admin") ? "oe-info" : "oe-checkmark",
                    style: "--ion-color-success",
                };
                break;
            }
            case 2: {
                this.icon = { color: "warning", name: "oe-warning", style: "--ion-color-warning" };
                break;
            }
            case 3: {
                this.icon = { color: "danger", name: "oe-error", style: "--ion-color-danger" };
                break;
            }
            default: {
                this.icon = null;
                break;
            }
        }
    }
}
