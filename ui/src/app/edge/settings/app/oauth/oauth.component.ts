import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { FormsModule, ReactiveFormsModule } from "@angular/forms";
import { ActivatedRoute, Router, RouterModule } from "@angular/router";
import { FormlyModule } from "@ngx-formly/core";
import { TranslateService } from "@ngx-translate/core";
import { JsonrpcResponseError } from "src/app/shared/jsonrpc/base";
import { ComponentJsonApiRequest } from "src/app/shared/jsonrpc/request/componentJsonApiRequest";
import { PipeComponentsModule } from "src/app/shared/pipe/pipe.module";
import { Edge, Service, Websocket } from "src/app/shared/shared";
import { environment } from "src/environments";
import { CommonUiModule } from "../../../../shared/common-ui.module";
import { DisconnectOAuthConnection } from "./jsonrpc/disconnectOAuthConnection";
import { GetAllOAuthProvider, OAuthMetaInfo } from "./jsonrpc/getAllOAuthProvider";
import { ConnectionState, GetOAuthConnectionState } from "./jsonrpc/getOAuthConnectionState";
import { OAuthCallbackService } from "./oauth-callback.service";

@Component({
    selector: OAuthIndexComponent.SELECTOR,
    templateUrl: "./oauth.component.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, PipeComponentsModule, RouterModule, FormsModule, FormlyModule, ReactiveFormsModule],
})
export class OAuthIndexComponent implements OnInit {
    public static readonly OAUTH_CORE_COMPONENT_ID = OAuthCallbackService.OAUTH_CORE_COMPONENT_ID;
    private static readonly SELECTOR = "oauth-index";

    protected metaInfos: (OAuthMetaInfo & {
        connectionState: null | ConnectionState;
    })[] = [];

    private readonly connectionStateSubscriptionId = "oauth-connection-state";

    private edge: undefined | Edge;
    private isDestroyed = false;
    private readonly destroyRef = inject(DestroyRef);

    public constructor(
        private service: Service,
        private websocket: Websocket,
        private route: ActivatedRoute,
        private router: Router,
        private translateService: TranslateService,
        private oauthCallbackService: OAuthCallbackService,
    ) {}

    public ngOnInit(): void {
        // registered up front, so a destroy while init() is still awaiting is detected
        this.destroyRef.onDestroy(() => (this.isDestroyed = true));
        this.init();
    }

    protected async initiateConnect(identifier: string) {
        const edge = this.edge;
        if (edge === undefined) {
            return;
        }
        await this.oauthCallbackService.initiateConnect(edge, identifier);
    }

    protected async disconnectOAuthConnection(identifier: string) {
        try {
            await this.edge?.sendRequest(
                this.websocket,
                new ComponentJsonApiRequest({
                    componentId: OAuthIndexComponent.OAUTH_CORE_COMPONENT_ID,
                    payload: new DisconnectOAuthConnection.Request({
                        identifier: identifier,
                    }),
                }),
            );
        } catch (e) {
            this.service.toast(
                this.translateService.instant("EDGE.CONFIG.APP.OAUTH.DISCONNECT_FAILED", {
                    error: e instanceof JsonrpcResponseError ? e.error.message : String(e),
                }),
                "danger",
            );
            // keep the edge-reported state: a thrown error means the edge did not disconnect
            return;
        }

        const metaInfo = this.metaInfos.find((e) => e.identifier === identifier);
        if (metaInfo) {
            metaInfo.connectionState = "NOT_CONNECTED";
        }
    }

    private async init() {
        this.edge = await this.service.getCurrentEdge();

        let response: GetAllOAuthProvider.Response;
        try {
            response = await this.edge.sendRequest<GetAllOAuthProvider.Response>(
                this.websocket,
                new ComponentJsonApiRequest({
                    componentId: OAuthIndexComponent.OAUTH_CORE_COMPONENT_ID,
                    payload: new GetAllOAuthProvider.Request(),
                }),
            );
        } catch (e) {
            this.service.toast(
                this.translateService.instant("EDGE.CONFIG.APP.OAUTH.PROVIDER_FETCH_FAILED", {
                    error: e instanceof JsonrpcResponseError ? e.error.message : String(e),
                }),
                "danger",
            );
            return;
        }

        this.metaInfos = response.result.metaInfos
            .sort((a, b) => a.identifier.localeCompare(b.identifier))
            .map((e) => {
                return { ...e, connectionState: null };
            });

        const edge = this.edge;
        if (this.isDestroyed || this.metaInfos.length === 0) {
            return;
        }

        // keeps the displayed state in sync with the edge, so an async
        // backend error (state flips back) becomes visible
        this.oauthCallbackService
            .observeConnectionStates(
                edge,
                this.connectionStateSubscriptionId,
                this.metaInfos.map((m) => m.identifier),
            )
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe((states) => {
                for (const m of this.metaInfos) {
                    const state = states[m.identifier];
                    if (state !== undefined) {
                        m.connectionState = state;
                    }
                }
            });

        this.metaInfos.forEach((metaInfo) => {
            // TODO theoretically could be one too much if connecting a account
            this.getConnectionState(metaInfo.identifier)
                .then((state) => {
                    if (metaInfo.connectionState === null) {
                        metaInfo.connectionState = state;
                    }
                })
                .catch((error) => console.error("Unable to get OAuth connection state", error));
        });

        const queryParams = this.route.snapshot.queryParams;
        const state: string | undefined = queryParams["state"];
        if (state === undefined || state === "") {
            return;
        }
        debugLog("State", state);

        // remove query params in url
        this.router.navigate(["device/" + this.edge.id + "/settings/app/oauth"]);

        const provider = await this.oauthCallbackService.handle(this.edge, {
            state: state,
            code: queryParams["code"] ?? null,
            errorName: queryParams["error_name"] ?? queryParams["error"] ?? null,
            errorDescription: queryParams["error_description"] ?? null,
        });
        const metaInfo = this.metaInfos.find((e) => e.identifier === provider);
        if (metaInfo !== undefined) {
            metaInfo.connectionState = "CONNECTED";
        }
    }

    private async getConnectionState(identifier: string): Promise<ConnectionState> {
        const edge = this.edge;
        if (edge === undefined) {
            throw Error();
        }

        const response = await edge.sendRequest<GetOAuthConnectionState.Response>(
            this.websocket,
            new ComponentJsonApiRequest({
                componentId: OAuthIndexComponent.OAUTH_CORE_COMPONENT_ID,
                payload: new GetOAuthConnectionState.Request({
                    identifier: identifier,
                }),
            }),
        );

        return response.result.connectionState;
    }
}

function debugLog(message: string, ...optionalParams: unknown[]) {
    if (environment.debugMode) {
        console.log(message, ...optionalParams);
    }
}
