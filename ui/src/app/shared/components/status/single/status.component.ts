import { CommonModule } from "@angular/common";
import { ChangeDetectionStrategy, Component, Input, OnDestroy, OnInit } from "@angular/core";
import { IonicModule, ModalController } from "@ionic/angular";
import { TranslateModule } from "@ngx-translate/core";
import { Subject } from "rxjs";
import { JsonrpcResponseSuccess } from "src/app/shared/jsonrpc/base";
import { ComponentJsonApiRequest } from "src/app/shared/jsonrpc/request/componentJsonApiRequest";
import { GetStateChannelsOfComponentRequest } from "src/app/shared/jsonrpc/request/getStateChannelsOfComponentRequest";
import { GetChannelsOfComponentResponse } from "src/app/shared/jsonrpc/response/getChannelsOfComponentResponse";
import { ChannelAddress, Service, Websocket } from "src/app/shared/shared";

import { Edge } from "../../edge/edge";
import { CategorizedComponents, EdgeConfig } from "../../edge/edgeconfig";

@Component({
    selector: StatusSingleComponent.SELECTOR,
    templateUrl: "./status.component.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonModule, TranslateModule, IonicModule],
})
export class StatusSingleComponent implements OnInit, OnDestroy {
    private static readonly SELECTOR = "oe-status-single";

    @Input() private edgeInput: Edge | null = null;

    public subscribedInfoChannels: ChannelAddress[] = [];
    public onInfoChannels: ChannelAddress[] = [];
    public edge: Edge | null = null;
    public config: EdgeConfig | null = null;
    public components: CategorizedComponents[] | null = null;

    protected channels: { [componentId: string]: { [channelId: string]: { text: string; level: string } } } = {};

    private stopOnDestroy: Subject<void> = new Subject<void>();

    constructor(
        public modalCtrl: ModalController,
        public service: Service,
        private websocket: Websocket,
    ) {}

    async ngOnInit() {
        this.edge = this.edgeInput ?? (await this.service.getCurrentEdge());

        this.config = this.edgeInput
            ? await this.edgeInput.getFirstValidConfig(this.websocket)
            : await this.service.getConfig();
        this.components = this.config.listActiveComponents([], this.service.translate);
        this.components.forEach((categorizedComponent) => {
            categorizedComponent.components.forEach((component) => {
                // Sets all arrow buttons to standard position (folded)
                component.showProperties = false;
                this.subscribedInfoChannels.push(new ChannelAddress(component.id, "State"));
            });
        });

        // Needs to subscribe on (current) edge because component is opened by app.component
        this.edge.subscribeChannels(this.websocket, StatusSingleComponent.SELECTOR, this.subscribedInfoChannels);
    }

    ngOnDestroy() {
        this.edge?.unsubscribeChannels(this.websocket, StatusSingleComponent.SELECTOR);
        this.stopOnDestroy.next();
        this.stopOnDestroy.complete();
    }

    public async subscribeInfoChannels(component: EdgeConfig.Component) {
        const channels = await this.getStateChannels(component.id);
        for (const key of Object.keys(channels)) {
            const channelAddress = new ChannelAddress(component.id, key);
            this.subscribedInfoChannels.push(channelAddress);
            this.onInfoChannels.push(channelAddress);
        }
        this.channels[component.id] = channels;
        this.edge?.subscribeChannels(this.websocket, StatusSingleComponent.SELECTOR, this.subscribedInfoChannels);
    }

    public unsubscribeInfoChannels(component: EdgeConfig.Component) {
        delete this.channels[component.id];
        // Removes unsubscribed elements from subscribedInfoChannels array
        this.onInfoChannels.forEach((onInfoChannel) => {
            this.subscribedInfoChannels.forEach((subChannel, index) => {
                if (onInfoChannel.channelId == subChannel.channelId && component.id == subChannel.componentId) {
                    this.subscribedInfoChannels.splice(index, 1);
                }
            });
        });
        // Unsubscribe the info channels of this component and clear them from onInfoChannels
        const removedChannels = this.onInfoChannels.filter((channel) => channel.componentId == component.id);
        this.onInfoChannels = this.onInfoChannels.filter((channel) => channel.componentId != component.id);
        if (removedChannels.length > 0) {
            this.edge?.unsubscribeFromChannels(StatusSingleComponent.SELECTOR, this.websocket, removedChannels);
        }
    }

    private getStateChannels(componentId: string): Promise<(typeof this.channels)["componentId"]> {
        return new Promise((resolve, reject) => {
            if (this.edge == null) {
                reject("No edge selected");
                return;
            }

            this.edge
                .sendRequest<JsonrpcResponseSuccess>(
                    this.websocket,
                    new ComponentJsonApiRequest({
                        componentId: "_componentManager",
                        payload: new GetStateChannelsOfComponentRequest({ componentId: componentId }),
                    }),
                )
                .then((response) => {
                    const data = response as GetChannelsOfComponentResponse;
                    const channels: (typeof this.channels)["componentId"] = {};
                    for (const item of data.result.channels) {
                        channels[item.id] = { text: item.text, level: item.level };
                    }
                    resolve(channels);
                })
                .catch(reject);
        });
    }
}
