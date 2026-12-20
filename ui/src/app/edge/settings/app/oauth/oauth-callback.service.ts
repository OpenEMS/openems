import { inject, Injectable } from "@angular/core";
import { TranslateService } from "@ngx-translate/core";
import { CookieService } from "ngx-cookie-service";
import { Observable } from "rxjs";
import { JsonrpcResponseError } from "src/app/shared/jsonrpc/base";
import { ComponentJsonApiRequest } from "src/app/shared/jsonrpc/request/componentJsonApiRequest";
import { ChannelAddress, Edge, Service, Websocket } from "src/app/shared/shared";
import { ObjectUtils } from "src/app/shared/utils/object/object-utils";
import { Connect } from "./jsonrpc/connect";
import { ConnectionState } from "./jsonrpc/getOAuthConnectionState";
import { InitiateConnect } from "./jsonrpc/initiateConnect";
import { buildOAuthConnectUrl, mapChannelValueToConnectionState } from "./oauth-utils";

export type OAuthCallbackQuery = {
    state: string | null;
    code: string | null;
    errorName: string | null;
    errorDescription: string | null;
};

type OAuthRedirectState = {
    state: string;
    oauthprovider: string;
};

@Injectable({ providedIn: "root" })
export class OAuthCallbackService {
    public static readonly OAUTH_CORE_COMPONENT_ID = "_oauth2";

    private readonly service = inject(Service);
    private readonly websocket = inject(Websocket);
    private readonly cookieService = inject(CookieService);
    private readonly translateService = inject(TranslateService);

    /**
     * Starts the OAuth flow: requests the connect data from the backend, remembers the redirect state in a cookie and
     * navigates to the provider.
     *
     * @param edge The current edge
     * @param identifier The identifier of the OAuth provider
     * @param additionalRedirectState Additional values to store in the redirect state cookie
     */
    public async initiateConnect(
        edge: Edge,
        identifier: string,
        additionalRedirectState: Record<string, unknown> = {},
    ): Promise<void> {
        try {
            // TODO add theme theme.theme
            const response = await edge.sendRequest<InitiateConnect.Response>(
                this.websocket,
                new ComponentJsonApiRequest({
                    componentId: OAuthCallbackService.OAUTH_CORE_COMPONENT_ID,
                    payload: new InitiateConnect.Request({
                        identifier: identifier,
                    }),
                }),
            );

            const result = response.result;
            // TODO add check if current base url is redirect url

            this.cookieService.set(
                "oauthredirectstate",
                JSON.stringify({
                    state: result.state,
                    href: window.location.pathname,
                    ...additionalRedirectState,
                    oauthprovider: identifier,
                }),
                { expires: 1, path: "/" },
            );

            window.open(buildOAuthConnectUrl(result), "_self");
        } catch (e) {
            this.service.toast(
                this.translateService.instant("EDGE.CONFIG.APP.OAUTH.INITIATE_CONNECT_FAILED", {
                    error: e instanceof JsonrpcResponseError ? e.error.message : String(e),
                }),
                "danger",
            );
        }
    }

    /**
     * Observes the connection states of the given OAuth providers. The channels are subscribed on subscription and
     * unsubscribed on teardown.
     *
     * @param edge The current edge
     * @param subscriptionId The id for the channel subscription
     * @param identifiers The identifiers of the OAuth providers
     * @returns The states by identifier; providers without a channel value are omitted
     */
    public observeConnectionStates(
        edge: Edge,
        subscriptionId: string,
        identifiers: string[],
    ): Observable<Record<string, ConnectionState>> {
        return new Observable((subscriber) => {
            const channels = identifiers.map((identifier) => new ChannelAddress(identifier, "OauthConnectionState"));
            edge.subscribeChannels(this.websocket, subscriptionId, channels);

            const subscription = edge.currentData.subscribe((data) => {
                const states: Record<string, ConnectionState> = {};
                for (const channel of channels) {
                    const value = data.channel[channel.toString()];
                    if (value !== undefined && value !== null) {
                        states[channel.componentId] = mapChannelValueToConnectionState(Number(value));
                    }
                }
                subscriber.next(states);
            });

            return () => {
                subscription.unsubscribe();
                edge.unsubscribeChannels(this.websocket, subscriptionId);
            };
        });
    }

    /**
     * Completes the OAuth flow after the redirect back from the provider: validates the redirect state, sends the
     * authorization code to the backend and informs the user about failures.
     *
     * @param edge The current edge
     * @param query The query parameters of the redirect
     * @param expectedProvider If set, a redirect state of another provider is silently ignored
     * @returns The identifier of the connected provider; null if nothing was connected
     */
    public async handle(
        edge: Edge,
        query: OAuthCallbackQuery,
        expectedProvider: string | null = null,
    ): Promise<string | null> {
        const redirectState = ObjectUtils.parseFromString<OAuthRedirectState>(
            this.cookieService.get("oauthredirectstate"),
        );
        if (redirectState === null) {
            this.service.toast(
                this.translateService.instant("EDGE.CONFIG.APP.OAUTH.REDIRECT_STATE_INVALID"),
                "warning",
            );
            return null;
        }

        if (expectedProvider !== null && redirectState.oauthprovider !== expectedProvider) {
            return null;
        }

        if (query.state !== redirectState.state) {
            this.service.toast(this.translateService.instant("EDGE.CONFIG.APP.OAUTH.STATES_MISMATCH"), "warning");
            return null;
        }

        if (query.code === null || query.code === "") {
            // the provider redirects with error parameters and without a code if the user cancels or the login fails
            const error = [query.errorName, query.errorDescription].filter((e) => e !== null && e !== "").join(": ");
            this.service.toast(
                this.translateService.instant("EDGE.CONFIG.APP.OAUTH.CONNECT_FAILED", { error }),
                "danger",
            );
            return null;
        }

        try {
            await edge.sendRequest(
                this.websocket,
                new ComponentJsonApiRequest({
                    componentId: OAuthCallbackService.OAUTH_CORE_COMPONENT_ID,
                    payload: new Connect.Request({
                        identifier: redirectState.oauthprovider,
                        code: query.code,
                        state: redirectState.state,
                    }),
                }),
            );
            return redirectState.oauthprovider;
        } catch (e) {
            this.service.toast(
                this.translateService.instant("EDGE.CONFIG.APP.OAUTH.UNABLE_TO_CONNECT_CODE", {
                    error: e instanceof JsonrpcResponseError ? e.error.message : String(e),
                }),
                "danger",
            );
            return null;
        } finally {
            this.cookieService.delete("oauthredirectstate", "/");
        }
    }
}
