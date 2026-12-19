import { DestroyRef, Signal, signal } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { compareVersions } from "compare-versions";
import { BehaviorSubject, firstValueFrom, Subject } from "rxjs";
import { filter } from "rxjs/operators";
import { SumState } from "src/app/index/shared/sumState";
import { environment } from "src/environments";
import { UnimplementedInEdgeError } from "../../errors/errors";
import { JsonrpcRequest, JsonrpcResponseSuccess } from "../../jsonrpc/base";
import { JsonRpcUtils } from "../../jsonrpc/jsonrpcutils";
import { CurrentDataNotification } from "../../jsonrpc/notification/currentDataNotification";
import { EdgeConfigNotification } from "../../jsonrpc/notification/edgeConfigNotification";
import { ScheduleNotification, SubscribeScheduleNotification as SubscribeScheduleRequest, } from "../../jsonrpc/notification/schedule-notification";
import { SystemLogNotification } from "../../jsonrpc/notification/systemLogNotification";
import { ComponentJsonApiRequest } from "../../jsonrpc/request/componentJsonApiRequest";
import { CreateComponentConfigRequest } from "../../jsonrpc/request/createComponentConfigRequest";
import { DeleteComponentConfigRequest } from "../../jsonrpc/request/deleteComponentConfigRequest";
import { EdgeRpcRequest } from "../../jsonrpc/request/edgeRpcRequest";
import { GetChannelRequest } from "../../jsonrpc/request/getChannelRequest";
import { GetChannelsOfComponentRequest } from "../../jsonrpc/request/getChannelsOfComponentRequest";
import { GetEdgeConfigRequest } from "../../jsonrpc/request/getEdgeConfigRequest";
import { GetPropertiesOfFactoryRequest } from "../../jsonrpc/request/getPropertiesOfFactoryRequest";
import { SubscribeChannelsRequest } from "../../jsonrpc/request/subscribeChannelsRequest";
import { SubscribeSystemLogRequest } from "../../jsonrpc/request/subscribeSystemLogRequest";
import { UpdateAppConfigRequest } from "../../jsonrpc/request/updateAppConfigRequest";
import { UpdateComponentConfigRequest } from "../../jsonrpc/request/updateComponentConfigRequest";
import { UpdateEdgeSettingsRequest } from "../../jsonrpc/request/updateEdgeSettingsRequest";
import { GetChannelResponse } from "../../jsonrpc/response/getChannelResponse";
import { Channel, GetChannelsOfComponentResponse } from "../../jsonrpc/response/getChannelsOfComponentResponse";
import { GetEdgeConfigResponse } from "../../jsonrpc/response/getEdgeConfigResponse";
import { GetPropertiesOfFactoryResponse } from "../../jsonrpc/response/getPropertiesOfFactoryResponse";
import { User } from "../../jsonrpc/shared";
import { ChannelAddress, EdgePermission, Service, SystemLog, Websocket } from "../../shared";
import { Role } from "../../type/role";
import { subscriptionSignal } from "../../type/signal/subscription-signal";
import { AssertionUtils } from "../../utils/assertions/assertions.utils";
import { StringUtils } from "../../utils/string/string.utils";
import { SharedBottomNavigationBar } from "../navigation/bottom-bar/shared";
import { NavigationId, NavigationTree } from "../navigation/shared";
import { GetSchedule } from "./config-components/energy/getSchedule";
import { CurrentData } from "./currentdata";
import { EdgeConfig } from "./edgeconfig";

export enum EdgeSettings {
    FAVORITES = "favorites",
}

interface EdgeSettingsConfig {
    [EdgeSettings.FAVORITES]?: {
        includes: string[];
        excludes: string[];
    };
}

type EdgeRpcSuccess<T> = JsonrpcResponseSuccess & {
    result: {
        payload: T;
    };
};

export class Edge {
    // holds current data
    public currentData: BehaviorSubject<CurrentData> = new BehaviorSubject<CurrentData>(new CurrentData({}));

    // holds system log
    public systemLog: Subject<SystemLog> = new Subject<SystemLog>();

    // determine if subscribe on channels was successful
    // used in live component to hide elements while no channel data available
    public subscribeChannelsSuccessful: boolean = false;
    public isSubscribed: boolean = false;

    // holds config
    private config: BehaviorSubject<EdgeConfig | null> = new BehaviorSubject<EdgeConfig | null>(null);
    private _config = signal<EdgeConfig | null>(null);

    /** Holds the latest schedule notification. */
    private schedule = subscriptionSignal<ScheduleNotification["params"]>((websocket, subscribe) =>
        this.sendStatefulRequest(websocket, new SubscribeScheduleRequest({ subscribe })),
    );
    private fallbackSchedule: Promise<GetSchedule.Response> | null = null;

    // holds currently subscribed channels, identified by source id
    private subscribedChannels: { [sourceId: string]: ChannelAddress[] } = {};
    private isRefreshConfigBlocked: boolean = false;
    private subscribeChannelsTimeout: ReturnType<typeof setTimeout> | null = null;

    constructor(
        public readonly id: string,
        public readonly comment: string,
        public readonly producttype: string,
        public readonly version: string,
        public readonly role: Role,
        public isOnline: boolean,
        public readonly lastmessage: Date,
        public readonly sumState: SumState,
        public readonly firstSetupProtocol: Date | null,
        public settings: EdgeSettingsConfig,
    ) {}

    public setIsSubscribed(isSubscribed: boolean) {
        this.isSubscribed = isSubscribed;
    }

    /**
     * Gets the edge number from the edge id.
     *
     * @example
     *     "xxxx1234" -> 1234
     *     "User1ID50" -> 50
     *
     * @returns The trailing number from the edge id, or null if none exists.
     */
    public getNameNumber(): number | null {
        return StringUtils.getTrailingNumber(this.id);
    }

    /**
     * Gets the Config. If not available yet, it requests it via Websocket.
     *
     * @deprecated Use {@link getConfigSignal}
     * @param websocket The Websocket connection
     */
    public getConfig(websocket: Websocket): BehaviorSubject<EdgeConfig | null> {
        if (this.config.value == null || !this.config.value.isValid()) {
            this.refreshConfig(websocket);
        }
        return this.config;
    }

    /** Gets the schedule subscription state, which holds the latest schedule once subscribed. */
    public getSchedule() {
        return this.schedule.asReadonly();
    }

    /**
     * Loads and caches the schedule via JSON-RPC request for edges without push notifications or when subscription
     * fails.
     *
     * @param websocket The Websocket
     * @param fromDate The start date for the schedule query
     * @returns The cached or freshly fetched schedule response
     */
    public loadFallbackSchedule(websocket: Websocket, fromDate: Date): Promise<GetSchedule.Response> {
        if (this.fallbackSchedule === null) {
            const request = GetSchedule.getSchedule(this, websocket, fromDate);
            this.fallbackSchedule = request;
            request.catch(() => {
                if (this.fallbackSchedule === request) {
                    this.fallbackSchedule = null;
                }
            });
        }
        return this.fallbackSchedule;
    }

    /**
     * Gets the Config.
     *
     * @param websocket The Websocket connection
     */
    public getConfigSignal(): Signal<EdgeConfig | null> {
        return this._config.asReadonly();
    }

    /** Gets the current config. If not available null. */
    public getCurrentConfig(): EdgeConfig | null {
        return this.config.value;
    }

    /**
     * Gets the first valid Config. If not available yet, it requests it via Websocket.
     *
     * @param websocket The Websocket connection
     */
    public getFirstValidConfig(websocket: Websocket): Promise<EdgeConfig> {
        return firstValueFrom(
            this.getConfig(websocket).pipe(
                filter((config): config is EdgeConfig => config != null && config.isValid()),
            ),
        );
    }

    /**
     * Gets a channel either from {@link EdgeConfig edgeconfig} or requests it from the edge.
     *
     * @param websocket The websocket to send a request if the channel is not included in the edgeconfig
     * @param channel The address of the channel to get
     * @returns A promise of the found channel
     */
    public async getChannel(websocket: Websocket, channel: ChannelAddress): Promise<Channel> {
        const response = await this.sendRequest<GetChannelResponse>(
            websocket,
            new ComponentJsonApiRequest({
                componentId: "_componentManager",
                payload: new GetChannelRequest({
                    componentId: channel.componentId,
                    channelId: channel.channelId,
                }),
            }),
        );

        return response.result.channel;
    }

    /**
     * Gets all channels of the component with the provided component id.
     *
     * @param websocket The websocket to send a request if the channels are not included in the edgeconfig
     * @param componentId The id of the component
     * @returns A promise with the reuslt channels
     */
    public async getChannels(websocket: Websocket, componentId: string): Promise<Channel[]> {
        const response = await this.sendRequest<GetChannelsOfComponentResponse>(
            websocket,
            new ComponentJsonApiRequest({
                componentId: "_componentManager",
                payload: new GetChannelsOfComponentRequest({
                    componentId: componentId,
                }),
            }),
        );

        return response.result.channels;
    }

    public async getFactoryProperties(
        websocket: Websocket,
        factoryId: string,
    ): Promise<[EdgeConfig.Factory, EdgeConfig.FactoryProperty[]]> {
        const response = await this.sendRequest<GetPropertiesOfFactoryResponse>(
            websocket,
            new ComponentJsonApiRequest({
                componentId: "_componentManager",
                payload: new GetPropertiesOfFactoryRequest({
                    factoryId,
                }),
            }),
        );
        return [response.result.factory, response.result.properties];
    }

    /** Called by Service, when this Edge is set as currentEdge. */
    public markAsCurrentEdge(websocket: Websocket): void {
        this.getConfig(websocket);
    }

    /**
     * Add Channels to subscription with checking websocket states first.
     *
     * @param websocket The Websocket
     * @param id A unique ID for this subscription (e.g. the component selector)
     * @param channels The subscribed Channel-Addresses
     */
    public subscribeChannelsWithState(websocket: Websocket, id: string, channels: ChannelAddress[]): void {
        if (!this.replaceSubscription(id, channels)) {
            return;
        }

        this.sendSubscribeChannelsWithState(websocket);
    }

    /**
     * Subscribes to {@link ScheduleNotification}s with checking websocket states first.
     *
     * The request is sent only once: calls while it is pending or after it succeeded send no further request. After a
     * failed request the next call tries again. Never rejects, the outcome is available via {@link getSchedule}.
     * Unsubscribes automatically once all owners are destroyed.
     *
     * @param websocket The Websocket
     * @param owner The DestroyRef of the caller, e.g. `inject(DestroyRef)` of a component
     */
    public subscribeScheduleWithState(websocket: Websocket, owner: DestroyRef): Promise<void> {
        if (!EdgePermission.hasScheduleNotification(this)) {
            return Promise.resolve();
        }

        return this.schedule.subscribe(websocket, owner);
    }

    /**
     * Re-subscribes to {@link ScheduleNotification}s after a websocket reconnect if already subscribed, and clears any
     * cached fallback schedule.
     *
     * @param websocket The Websocket
     */
    public resubscribeSchedule(websocket: Websocket): Promise<void> {
        this.fallbackSchedule = null;
        if (!EdgePermission.hasScheduleNotification(this)) {
            return Promise.resolve();
        }

        return this.schedule.resubscribe(websocket);
    }

    /**
     * Unsubscribes from {@link ScheduleNotification}s and forgets the latest schedule.
     *
     * @param websocket The Websocket
     */
    public unsubscribeSchedule(websocket: Websocket): Promise<void> {
        this.fallbackSchedule = null;
        return this.schedule.unsubscribe(websocket);
    }

    /**
     * Add Channels to subscription
     *
     * @param websocket The Websocket
     * @param id A unique ID for this subscription (e.g. the component selector)
     * @param channels The subscribed Channel-Addresses
     */
    public subscribeChannels(websocket: Websocket, id: string, channels: ChannelAddress[]): void {
        if (!this.replaceSubscription(id, channels)) {
            return;
        }

        this.sendSubscribeChannels(websocket);
    }

    /**
     * Refreshes Channels subscriptions on websocket reconnect.
     *
     * @param websocket The Websocket
     */
    public subscribeChannelsOnReconnect(websocket: Websocket): void {
        if (Object.keys(this.subscribedChannels).length > 0) {
            this.sendSubscribeChannels(websocket);
        }
    }

    /**
     * Removes Channels from subscription
     *
     * @deprecated Use `unsubscribeFromChannels` instead.
     * @param websocket The Websocket
     * @param id The unique ID for this subscription
     * @todo Should be removed
     */
    public unsubscribeChannels(websocket: Websocket, id: string): void {
        const subscribedChannelsById = this.subscribedChannels[id];
        if (subscribedChannelsById == null) {
            return;
        }

        this.removeChannelSubscription(id);

        const remainingChannels = new Set(
            Object.values(this.subscribedChannels)
                .flat()
                .map((channel) => channel.toString()),
        );

        // Skip the request if other subscriptions still cover all removed channels
        if (subscribedChannelsById.every((channel) => remainingChannels.has(channel.toString()))) {
            return;
        }

        this.sendSubscribeChannels(websocket);
    }

    /**
     * Removes all Channels from subscription
     *
     * @param websocket The Websocket
     */
    public unsubscribeAllChannels(websocket: Websocket) {
        this.subscribedChannels = {};
        this.sendSubscribeChannels(websocket);
    }

    /**
     * Unsubscribes from passed channels
     *
     * @param websocket The Websocket
     * @param channels The channels
     * @todo Should be renamed to `unsubscribeChannels` after unsubscribeChannels is removed
     */
    public unsubscribeFromChannels(subscribeId: string, websocket: Websocket, channels: ChannelAddress[]) {
        const subscribedChannelIds = new Set(channels.map((channel) => channel.toString()));
        const currentSubscription = this.subscribedChannels[subscribeId];

        if (currentSubscription == null) {
            return;
        }

        const remainingChannels = currentSubscription.filter(
            (channel) => !subscribedChannelIds.has(channel.toString()),
        );

        if (remainingChannels.length === 0) {
            this.removeChannelSubscription(subscribeId);
        } else {
            this.subscribedChannels[subscribeId] = remainingChannels;
        }

        this.sendSubscribeChannels(websocket);
    }

    /**
     * Subscribe to System-Log
     *
     * @param websocket The Websocket
     */
    public subscribeSystemLog(websocket: Websocket): Promise<JsonrpcResponseSuccess> {
        return this.sendRequest(websocket, new SubscribeSystemLogRequest({ subscribe: true }));
    }

    /**
     * Unsubscribe from System-Log
     *
     * @param websocket The Websocket
     */
    public unsubscribeSystemLog(websocket: Websocket): Promise<JsonrpcResponseSuccess> {
        return this.sendRequest(websocket, new SubscribeSystemLogRequest({ subscribe: false }));
    }

    /** Handles a EdgeConfigNotification */
    public handleEdgeConfigNotification(message: EdgeConfigNotification): void {
        const config = new EdgeConfig(this, message.params);
        this.config.next(config);
        this._config.set(config);
    }

    /** Handles a CurrentDataNotification */
    public handleCurrentDataNotification(message: CurrentDataNotification): void {
        this.currentData.next(new CurrentData(message.params));
    }

    /** Handles a SystemLogNotification */
    public handleSystemLogNotification(message: SystemLogNotification): void {
        this.systemLog.next(message.params.line);
    }

    /** Handles a ScheduleNotification */
    public handleScheduleNotification(message: ScheduleNotification): void {
        this.schedule.handle(message.params);
    }

    /**
     * Creates a configuration for a OpenEMS Edge Component.
     *
     * @param ws The Websocket
     * @param factoryPId The OpenEMS Edge Factory-PID
     * @param properties The properties to be updated.
     */
    public createComponentConfig(
        ws: Websocket,
        factoryPid: string,
        properties: CreateComponentConfigRequest["params"]["properties"],
    ): Promise<JsonrpcResponseSuccess> {
        const request = new CreateComponentConfigRequest({
            factoryPid: factoryPid,
            properties: properties,
        });
        return this.sendRequest(ws, request);
    }

    /**
     * Creates a configuration for a OpenEMS Edge Component.
     *
     * @param ws The Websocket
     * @param factoryPId The OpenEMS Edge Factory-PID
     * @param properties The properties to be updated.
     */
    public createComponentConfigWithState(
        ws: Websocket,
        factoryPid: string,
        properties: CreateComponentConfigRequest["params"]["properties"],
    ): Promise<JsonrpcResponseSuccess> {
        const request = new CreateComponentConfigRequest({
            factoryPid: factoryPid,
            properties: properties,
        });
        return this.sendStatefulRequest(ws, request);
    }

    /**
     * Updates the configuration of a OpenEMS Edge Component.
     *
     * @param ws The Websocket
     * @param componentId The OpenEMS Edge Component-ID
     * @param properties The properties to be updated.
     */
    public updateComponentConfig(
        ws: Websocket,
        componentId: string,
        properties: UpdateComponentConfigRequest["params"]["properties"],
    ): Promise<JsonrpcResponseSuccess> {
        const request = new UpdateComponentConfigRequest({
            componentId: componentId,
            properties: properties,
        });
        return this.sendRequest(ws, request);
    }

    /**
     * Updates the configuration of a OpenEMS Edge Component.
     *
     * @param ws The Websocket
     * @param componentId The OpenEMS Edge Component-ID
     * @param properties The properties to be updated.
     */
    public updateComponentConfigWithState(
        ws: Websocket,
        componentId: string,
        properties: UpdateComponentConfigRequest["params"]["properties"],
    ): Promise<JsonrpcResponseSuccess> {
        const request = new UpdateComponentConfigRequest({
            componentId: componentId,
            properties: properties,
        });
        return this.sendStatefulRequest(ws, request);
    }

    /**
     * Deletes the configuration of a OpenEMS Edge Component.
     *
     * @param ws The Websocket
     * @param componentId The OpenEMS Edge Component-ID
     */
    public deleteComponentConfig(ws: Websocket, componentId: string): Promise<JsonrpcResponseSuccess> {
        const request = new DeleteComponentConfigRequest({
            componentId: componentId,
        });
        return this.sendRequest(ws, request);
    }

    /**
     * Deletes the configuration of a OpenEMS Edge Component.
     *
     * @param ws The Websocket
     * @param componentId The OpenEMS Edge Component-ID
     */
    public deleteComponentConfigWithState(ws: Websocket, componentId: string): Promise<JsonrpcResponseSuccess> {
        const request = new DeleteComponentConfigRequest({
            componentId: componentId,
        });
        return this.sendRequest(ws, request);
    }

    /**
     * Sends a JSON-RPC Request. The Request is wrapped in a EdgeRpcRequest.
     *
     * @param ws The Websocket
     * @param request The JSON-RPC Request
     * @param responseCallback The JSON-RPC Response callback
     */
    public sendRequest<T = JsonrpcResponseSuccess>(ws: Websocket, request: JsonrpcRequest): Promise<T> {
        const wrap = new EdgeRpcRequest({ edgeId: this.id, payload: request });
        return new Promise((resolve, reject) => {
            ws.sendRequest<EdgeRpcSuccess<T>>(wrap)
                .then((response) => {
                    resolve(response.result.payload);
                })
                .catch((reason) => {
                    reject(reason);
                });
        });
    }

    /**
     * Sends a JSON-RPC Request. The Request is wrapped in a EdgeRpcRequest.
     *
     * @param ws The Websocket
     * @param request The JSON-RPC Request
     * @param responseCallback The JSON-RPC Response callback
     */
    public sendStatefulRequest<T = JsonrpcResponseSuccess>(ws: Websocket, request: JsonrpcRequest): Promise<T> {
        const wrap = new EdgeRpcRequest({ edgeId: this.id, payload: request });
        return new Promise((resolve, reject) => {
            ws.sendStatefulRequest<EdgeRpcSuccess<T>>(wrap)
                .then((response) => {
                    resolve(response.result.payload);
                })
                .catch((reason) => {
                    reject(reason);
                });
        });
    }

    /**
     * Updates the configuration of a OpenEMS Edge App.
     *
     * @param ws The Websocket
     * @param componentId The OpenEMS Edge Component-ID that the app is searched by
     * @param properties The properties to be updated.
     */
    public updateAppConfig(
        ws: Websocket,
        componentId: string,
        properties: { name: string; value: string | number | boolean | Array<unknown> }[],
    ): Promise<JsonrpcResponseSuccess> {
        const jsonObject = properties.reduce<Record<string, string | number | boolean | Array<unknown>>>(
            (acc, current) => {
                acc[current.name] = current.value;
                return acc;
            },
            {},
        );
        const payload = new UpdateAppConfigRequest({
            componentId: componentId,
            properties: jsonObject,
        });
        const request = new ComponentJsonApiRequest({
            componentId: "_appManager",
            payload: payload,
        });
        return this.sendRequest(ws, request);
    }

    /**
     * Mark this edge as online or offline
     *
     * @param isOnline
     */
    public setOnline(isOnline: boolean): void {
        this.isOnline = isOnline;
    }

    /**
     * Returns whether the given version is higher than the Edge' version
     *
     * Example: {{ edge.isVersionAtLeast('2018.9') }}
     *
     * @param version
     */
    public isVersionAtLeast(version: string): boolean {
        return compareVersions(this.version, version) >= 0;
    }

    /**
     * Determines if the version of the edge is a SNAPSHOT. Version strings are built like
     * `major.minor.patch-branch.date.hash`. So any version string that contains a hyphen is a SNAPSHOT.
     *
     * @returns True if the version of the edge is a SNAPSHOT
     */
    public isSnapshot(): boolean {
        return this.version.includes("-");
    }

    /**
     * Evaluates whether the current Role is equal or more privileged than the given Role.
     *
     * @param role The compared Role
     * @returns True if the current Role is equal or more privileged than the given Role
     */
    public roleIsAtLeast(role: Role | string): boolean {
        return Role.isAtLeast(this.role, role);
    }

    /**
     * Gets the Role of the Edge as a human-readable string.
     *
     * @returns The name of the role
     */
    public getRoleString(): string {
        return Role[this.role].toLowerCase();
    }

    /**
     * Gets the navigation tree
     *
     * @param navigationTree Current navigation tree
     * @param translate The translate
     * @returns The new navigation tree
     */
    public createNavigationTree(translate: TranslateService, edge: Edge, service: Service, user: User): NavigationTree {
        const config = this.getConfigSignal()();
        AssertionUtils.assertIsDefined(config);
        const sharedBottomNavigationBarTree = SharedBottomNavigationBar.getNavigationTree(
            edge,
            config,
            translate,
            service,
            user,
        );
        const baseNavigationTree: (translate: TranslateService) => ConstructorParameters<typeof NavigationTree> = (
            translate,
        ) => [
            NavigationId.ROOT,
            { baseString: "device/" + edge.id },
            { name: "oe-cockpit" },
            "root",
            "icon",
            sharedBottomNavigationBarTree,
            null,
            { hideFavorite: true },
        ];

        const _baseNavigationTree: ConstructorParameters<typeof NavigationTree> = baseNavigationTree(
            translate,
        ).slice() as ConstructorParameters<typeof NavigationTree>;
        const navigationTree = new NavigationTree(..._baseNavigationTree);
        return navigationTree;
    }

    /**
     * Updates the settings for this edge.
     *
     * @param key The key to update
     * @param value The value for given key
     */
    public async updateEdgeSettingsWithProperty<K extends keyof EdgeSettingsConfig>(
        key: K,
        value: EdgeSettingsConfig[K],
        websocket: Websocket,
    ) {
        const updatedSettings: Edge["settings"] = { ...this.settings, [key]: value };
        const [err, _result] = await this.updateEdgeSettings(updatedSettings, websocket);
        if (err !== null) {
            throw err;
        }

        this.settings = updatedSettings;
        return Promise.resolve();
    }

    public getFavoritesFromSettings(): (typeof this.settings)[EdgeSettings.FAVORITES] {
        const favorites = this.settings?.[EdgeSettings.FAVORITES];
        return {
            includes: Array.isArray(favorites?.includes) ? favorites.includes : [],
            excludes: Array.isArray(favorites?.excludes) ? favorites.excludes : [],
        };
    }

    /** Cleans up the schedule subscription when the edge is no longer needed. */
    public destroy(websocket: Websocket): void {
        void this.unsubscribeSchedule(websocket);
    }

    /** Removes the channel subscription entry for the given subscription id. */
    private removeChannelSubscription(subscriptionId: string): void {
        this.subscribedChannels = Object.fromEntries(
            Object.entries(this.subscribedChannels).filter(([id]) => id !== subscriptionId),
        );
    }

    /**
     * Replaces the channel subscription of the given subscription id and returns whether the union of all subscriptions
     * changed.
     *
     * @param id A unique ID for this subscription (e.g. the component selector)
     * @param channels The subscribed Channel-Addresses
     * @returns True if the union of all subscriptions changed, i.e. the new state must be sent to the server
     */
    private replaceSubscription(id: string, channels: ChannelAddress[]): boolean {
        const unionBefore = this.getSubscribedChannelIds();
        this.subscribedChannels[id] = Array.of(...new Set([...(this.subscribedChannels[id] ?? []), ...channels]));
        const unionAfter = this.getSubscribedChannelIds();
        return (
            unionBefore.size !== unionAfter.size || Array.from(unionBefore).some((channel) => !unionAfter.has(channel))
        );
    }

    /** Gets the ids of all channels across all current subscriptions. */
    private getSubscribedChannelIds(): Set<string> {
        return new Set(
            Object.values(this.subscribedChannels)
                .flat()
                .map((channel) => channel.toString()),
        );
    }

    /** Refresh the config. */
    private refreshConfig(websocket: Websocket): void {
        // make sure to send not faster than every 1000 ms
        if (this.isRefreshConfigBlocked) {
            return;
        }
        // block refreshConfig()
        this.isRefreshConfigBlocked = true;
        setTimeout(() => {
            // unblock refreshConfig()
            this.isRefreshConfigBlocked = false;
        }, 1000);

        const request = new GetEdgeConfigRequest();
        this.sendRequest(websocket, request)
            .then((response) => {
                const edgeConfigResponse = response as GetEdgeConfigResponse;
                const config = new EdgeConfig(this, edgeConfigResponse.result);
                this.config.next(config);
                this._config.set(config);
            })
            .catch((reason) => {
                console.warn("Unable to refresh config", reason);
                const config = new EdgeConfig(this);
                this.config.next(config);
                this._config.set(config);
            });
    }

    /**
     * Sends a SubscribeChannelsRequest for all Channels in 'this.subscribedChannels'
     *
     * @param websocket The Websocket
     */
    private sendSubscribeChannels(websocket: Websocket): void {
        // make sure to send not faster than every 100 ms
        if (this.subscribeChannelsTimeout == null) {
            this.subscribeChannelsTimeout = setTimeout(() => {
                // reset subscribeChannelsTimeout
                this.subscribeChannelsTimeout = null;

                // merge channels from currentDataSubscribes
                const channels: ChannelAddress[] = [];
                for (const componentId in this.subscribedChannels) {
                    channels.push(...this.subscribedChannels[componentId]);
                }
                const request = new SubscribeChannelsRequest(channels);
                this.sendRequest(websocket, request)
                    .then(() => {
                        this.subscribeChannelsSuccessful = true;
                    })
                    .catch((reason) => {
                        this.subscribeChannelsSuccessful = false;
                        console.warn(reason);
                    });
            }, 100);
        }
    }
    /**
     * Sends a SubscribeChannelsRequest for all Channels in 'this.subscribedChannels'
     *
     * @param websocket The Websocket
     */
    private sendSubscribeChannelsWithState(websocket: Websocket): void {
        // make sure to send not faster than every 100 ms
        if (this.subscribeChannelsTimeout == null) {
            this.subscribeChannelsTimeout = setTimeout(() => {
                // reset subscribeChannelsTimeout
                this.subscribeChannelsTimeout = null;

                // merge channels from currentDataSubscribes
                const channels: ChannelAddress[] = [];
                for (const componentId in this.subscribedChannels) {
                    channels.push(...this.subscribedChannels[componentId]);
                }
                const request = new SubscribeChannelsRequest(channels);
                this.sendStatefulRequest(websocket, request)
                    .then(() => {
                        this.subscribeChannelsSuccessful = true;
                    })
                    .catch((reason) => {
                        this.subscribeChannelsSuccessful = false;
                        console.warn(reason);
                    });
            }, 100);
        }
    }

    /**
     * Updates the edge settings.
     *
     * @param settings The new settings to use
     * @returns A Promise with either an Error or a JsonrpcResponseSuccess
     */
    private updateEdgeSettings(
        settings: typeof this.settings,
        websocket: Websocket,
    ): Promise<[Error | null, JsonrpcResponseSuccess | null]> {
        const request = new UpdateEdgeSettingsRequest({ edgeId: this.id, settings: settings });
        if (environment.backend === "OpenEMS Edge") {
            return Promise.resolve([new UnimplementedInEdgeError(request), null]);
        }
        return JsonRpcUtils.handle(websocket.sendRequest(request));
    }
}
