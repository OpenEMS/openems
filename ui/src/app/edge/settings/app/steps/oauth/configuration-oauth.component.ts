import { ChangeDetectionStrategy, Component, effect, inject, Input, signal, untracked } from "@angular/core";
import { ActivatedRoute, Router } from "@angular/router";
import { CookieService } from "ngx-cookie-service";
import { v4 as uuidv4 } from "uuid";

import { PlatFormService } from "src/app/platform.service";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { FlatWidgetButtonComponent } from "src/app/shared/components/flat/flat-widget-button/flat-widget-button";
import { HelpPopoverButtonComponent } from "src/app/shared/components/shared/view-component/help-popover/help-popover";
import { ComponentJsonApiRequest } from "src/app/shared/jsonrpc/request/componentJsonApiRequest";
import { RouteService } from "src/app/shared/service/route/route.service";
import { Edge, Service, Websocket } from "src/app/shared/shared";
import { ObjectUtils } from "src/app/shared/utils/object/object-utils";
import { Environment, environment } from "src/environments";
import { GetAppAssistant } from "../../jsonrpc/getAppAssistant";
import { DisconnectOAuthConnection } from "../../oauth/jsonrpc/disconnectOAuthConnection";
import { ConnectionState } from "../../oauth/jsonrpc/getOAuthConnectionState";
import { OAuthCallbackService } from "../../oauth/oauth-callback.service";
import { OAuthIndexComponent } from "../../oauth/oauth.component";

@Component({
    selector: ConfigurationOAuthComponent.SELECTOR,
    templateUrl: "./configuration-oauth.component.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, FlatWidgetButtonComponent, HelpPopoverButtonComponent],
})
export class ConfigurationOAuthComponent {
    private static readonly SELECTOR = "configuration-oauth";

    @Input() public instanceProperties: { [key: string]: string | number } = {};
    @Input({ required: true }) public step!: Extract<
        GetAppAssistant.AppConfigurationStep,
        { type: GetAppAssistant.AppConfigurationStepType.OAUTH }
    >;

    protected environment: Environment = environment;
    protected connectionState = signal<ConnectionState>("VALIDATING");
    protected isApp: boolean = false;

    private readonly channelSubscriptionId = uuidv4();

    private service = inject(Service);
    private websocket = inject(Websocket);
    private cookieService = inject(CookieService);
    private route = inject(ActivatedRoute);
    private routeService = inject(RouteService);
    private router = inject(Router);
    private platformService = inject(PlatFormService);
    private oauthCallbackService = inject(OAuthCallbackService);

    private edge: Edge | null = null;

    constructor() {
        effect(async (onCleanup) => {
            this.isApp = this.platformService.getDevice().isApp();

            const currentEdge = this.service.currentEdge();

            this.edge = currentEdge;
            if (!currentEdge) {
                return;
            }

            const oauthProviderName = this.getOAuthProvider();
            if (!oauthProviderName) {
                return;
            }

            const subscription = this.oauthCallbackService
                .observeConnectionStates(currentEdge, this.channelSubscriptionId, [oauthProviderName])
                .subscribe((states) => {
                    const state = states[oauthProviderName];
                    if (state !== undefined) {
                        untracked(() => this.connectionState.set(state));
                    }
                });

            onCleanup(() => subscription.unsubscribe());

            this.connectCode();
        });
    }

    protected async initiateConnect() {
        const identifier = this.getOAuthProvider();
        const edge = this.edge;
        if (!edge || !identifier || this.connectionState() === "CONNECTED") {
            return;
        }

        await this.oauthCallbackService.initiateConnect(edge, identifier, {
            queryParams: {
                appId: this.routeService.getQueryParam<string>("appId") ?? "",
            },
        });
    }

    protected async disconnectOAuthConnection() {
        const identifier = this.getOAuthProvider();
        if (!identifier || this.connectionState() !== "CONNECTED") {
            return;
        }
        await this.edge?.sendRequest(
            this.websocket,
            new ComponentJsonApiRequest({
                componentId: OAuthIndexComponent.OAUTH_CORE_COMPONENT_ID,
                payload: new DisconnectOAuthConnection.Request({
                    identifier: identifier,
                }),
            }),
        );
    }

    protected getOAuthProvider(): string | null {
        const result = this.instanceProperties?.[this.step.params.componentIdPropertyPath as string];
        if (result !== null && result !== undefined && typeof result === "string") {
            return result;
        }
        return null;
    }

    private async connectCode() {
        const edge = this.edge;
        const identifier = this.getOAuthProvider();
        if (edge == null || identifier === null) {
            return;
        }

        const oauthRedirectState = ObjectUtils.parseFromString<{ oauthprovider: string }>(
            this.cookieService.get("oauthredirectstate"),
        );
        if (oauthRedirectState == null || oauthRedirectState.oauthprovider !== identifier) {
            return;
        }

        // without redirect parameters this is a regular page load
        if (!this.routeService.getQueryParam<string>("state")) {
            return;
        }

        const query = {
            state: this.routeService.getQueryParam<string>("state") ?? null,
            code: this.routeService.getQueryParam<string>("code") ?? null,
            errorName:
                this.routeService.getQueryParam<string>("error_name") ??
                this.routeService.getQueryParam<string>("error") ??
                null,
            errorDescription: this.routeService.getQueryParam<string>("error_description") ?? null,
        };

        // remove query params from url
        const appId = this.routeService.getQueryParam<string>("appId");
        this.router.navigate([this.router.url.split("?")[0]], {
            queryParams: {
                appId: appId ?? "",
            },
        });

        await this.oauthCallbackService.handle(edge, query, identifier);
    }
}
