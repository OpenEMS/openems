import { Directive, effect, EffectRef, Inject, inject, Injector, OnDestroy } from "@angular/core";
import { Subscription } from "rxjs";
import { takeUntil } from "rxjs/operators";
import { v4 as uuidv4 } from "uuid";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";
import { DataService } from "../../shared/components/shared/dataservice";
import { ChannelAddress, CurrentData, Edge, Service, Websocket } from "../../shared/shared";

@Directive()
export class LiveDataService extends DataService implements OnDestroy {
    private subscribeId: string = uuidv4();
    private subscribedChannels: ChannelAddress[] = [];
    private currentDataSubscription: Subscription | null = null;
    private subscription: EffectRef | null = null;
    private injector: Injector = inject(Injector);

    constructor(
        @Inject(Websocket) protected websocket: Websocket,
        @Inject(Service) protected service: Service,
    ) {
        super(service);
    }

    ngOnDestroy() {
        if (this == null) {
            return;
        }

        this.currentDataSubscription?.unsubscribe();
        this.currentDataSubscription = null;
        this.lastUpdatedSubscription?.unsubscribe();
        this.lastUpdatedSubscription = null;
        this.edge?.unsubscribeFromChannels(this.subscribeId, this.websocket, this.subscribedChannels);
        this.stopOnDestroy?.next();
        this.stopOnDestroy?.complete();
        this.subscription?.destroy();
    }

    public subscribeChannels(channels: ChannelAddress[], edge: Edge | null, _componentId?: string) {
        AssertionUtils.assertIsDefined(edge);

        if (this.edge != null && this.edge.id !== edge.id) {
            if (this.subscribedChannels.length > 0) {
                this.edge.unsubscribeFromChannels(this.subscribeId, this.websocket, this.subscribedChannels);
            }
            this.currentDataSubscription?.unsubscribe();
            this.currentDataSubscription = null;
            this.lastUpdatedSubscription?.unsubscribe();
            this.lastUpdatedSubscription = null;
            this.subscribedChannels = [];
            this.currentValue.set({ allComponents: {} });
        }

        const subscribedChannelIds = new Set(this.subscribedChannels.map((channel) => channel.toString()));
        // Requested channels that are not yet subscribed
        const unsubscribedChannels = channels.filter((channel) => !subscribedChannelIds.has(channel.toString()));

        if (unsubscribedChannels.length === 0 && this.currentDataSubscription != null) {
            return;
        }

        this.subscribedChannels.push(...unsubscribedChannels);

        this.edge = edge;
        if (this.subscribedChannels.length > 0) {
            edge.subscribeChannels(this.websocket, this.subscribeId, this.subscribedChannels);
        }

        if (this.currentDataSubscription == null) {
            // Subscribe once to the active edge's currentData stream
            this.currentDataSubscription = edge.currentData
                .pipe(takeUntil(this.stopOnDestroy))
                .subscribe((currentData) => {
                    this.applyCurrentData(currentData.channel);
                });
        } else {
            // Apply latest cached values immediately for newly added channels
            this.applyCurrentData(edge.currentData.value.channel);
        }
    }

    public unsubscribeFromChannels(channels: ChannelAddress[]) {
        this.lastUpdated.set(null);
        this.edge?.unsubscribeFromChannels(this.subscribeId, this.websocket, channels);
        const channelIds = new Set(channels.map((channel) => channel.toString()));
        this.subscribedChannels = this.subscribedChannels.filter((channel) => !channelIds.has(channel.toString()));

        const remainingComponents = Object.fromEntries(
            Object.entries(this.currentValue().allComponents).filter(([id]) => !channelIds.has(id)),
        );
        this.currentValue.set({ allComponents: remainingComponents });

        if (this.subscribedChannels.length === 0) {
            this.currentDataSubscription?.unsubscribe();
            this.currentDataSubscription = null;
        }
    }

    public override refresh(ev: CustomEvent) {
        this.currentValue.set({ allComponents: {} });
        this.edge?.subscribeChannelsWithState(this.websocket, this.subscribeId, this.subscribedChannels);
        setTimeout(() => {
            (ev.target as HTMLIonRefresherElement).complete();
        }, 1000);
    }

    /**
     * Gets the first valid --non null/undefined-- value for passed channels and unsubscribes afterwards
     *
     * @param channelAddresses The channel addresses
     * @param timeoutMs The timeout in milliseconds to wait for valid data before rejecting the promise
     * @returns The currentData for thes channelAddresses
     */
    public async subscribeAndGetFirstValidValueForChannels(
        channelAddresses: ChannelAddress[],
        componentId: string,
    ): Promise<CurrentData> {
        this.subscribeChannels(channelAddresses, this.edge, componentId);
        return new Promise<CurrentData>((res, rej) => {
            const subscription = effect(
                () => {
                    const currentValue = this.currentValue();
                    const allValuesValid = channelAddresses.every(
                        (channel) => currentValue.allComponents[channel.toString()] != null,
                    );

                    if (!allValuesValid) {
                        return;
                    }

                    this.unsubscribeFromChannels(channelAddresses);

                    const allComponents = channelAddresses.reduce<CurrentData["allComponents"]>((result, channel) => {
                        const address = channel.toString();
                        result[address] = currentValue.allComponents[address];
                        return result;
                    }, {});
                    res({ allComponents });
                    subscription.destroy();
                },
                { injector: this.injector },
            );
        });
    }

    /**
     * Gets the first valid --non null/undefined-- value for this channel
     *
     * @param channelAddress The channel address
     * @returns A non null/undefined value
     */
    public async getFirstValidValueForChannel<T = any>(channelAddress: ChannelAddress): Promise<T | null> {
        return new Promise<any>((res) => {
            this.subscription = effect(
                () => {
                    const currentValue = this.currentValue();

                    if (!currentValue) {
                        res(null);
                    }
                    const channelValue = currentValue.allComponents[channelAddress.toString()];

                    if (channelValue != null) {
                        res(channelValue);
                    }
                },
                { injector: this.injector },
            );
        });
    }

    private applyCurrentData(channel: { [id: string]: unknown }): void {
        const allComponents: { [id: string]: unknown } = { ...this.currentValue().allComponents };
        for (const channelAddress of this.subscribedChannels) {
            const ca = channelAddress.toString();
            allComponents[ca] = channel[ca];
        }

        this.currentValue.set({ allComponents });
        this.lastUpdated.set(new Date());
    }
}
