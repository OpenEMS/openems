// @ts-strict-ignore
import { ChangeDetectorRef, Directive, Inject, Input, OnDestroy, OnInit } from "@angular/core";
import { FormBuilder, FormGroup } from "@angular/forms";
import { ActivatedRoute } from "@angular/router";
import { ModalController } from "@ionic/angular";
import { TranslateService } from "@ngx-translate/core";
import { Subject, Subscription } from "rxjs";
import { takeUntil } from "rxjs/operators";
import { v4 as uuidv4 } from "uuid";
import { ChannelAddress, CurrentData, Edge, EdgeConfig, Service, Utils, Websocket } from "src/app/shared/shared";
import { AssertionUtils } from "src/app/shared/utils/assertions/assertions.utils";

import { Role } from "../../type/role";
import { Converter } from "../shared/converter";
import { TextIndentation } from "./modal-line/modal-line";

@Directive()
export abstract class AbstractModal implements OnInit, OnDestroy {
    @Input() public component: EdgeConfig.Component | null = null;

    /** Enum for User Role */
    public readonly Role = Role;

    /** Enum for Indentation */
    public readonly TextIndentation = TextIndentation;

    public readonly Utils = Utils;
    public readonly Converter = Converter;

    public isInitialized: boolean = false;
    public edge: Edge | null = null;
    public config: EdgeConfig = null;
    public stopOnDestroy: Subject<void> = new Subject<void>();
    public formGroup: FormGroup | null = null;

    /** Should be used to unsubscribe from all subscribed observables at once */
    protected subscription: Subscription = new Subscription();

    private id: string = uuidv4();
    private detectChangesIntervalId: ReturnType<typeof setInterval> | null = null;

    constructor(
        @Inject(Websocket) protected websocket: Websocket,
        @Inject(ActivatedRoute) protected route: ActivatedRoute,
        @Inject(Service) protected service: Service,
        @Inject(ModalController) public modalController: ModalController,
        @Inject(TranslateService) protected translate: TranslateService,
        @Inject(FormBuilder) public formBuilder: FormBuilder,
        public ref: ChangeDetectorRef,
    ) {
        ref.detach();
        this.detectChangesIntervalId = setInterval(() => {
            this.ref.detectChanges(); // manually trigger change detection
        }, 100);
    }

    public ngOnDestroy() {
        if (this.detectChangesIntervalId != null) {
            clearInterval(this.detectChangesIntervalId);
            this.detectChangesIntervalId = null;
        }

        this.edge?.unsubscribeFromChannels(this.id, this.websocket, this.getChannelAddresses());
        this.subscription.unsubscribe();

        // Unsubscribe from CurrentData subject
        this.stopOnDestroy.next();
        this.stopOnDestroy.complete();
    }

    public ngOnInit() {
        this.service.getCurrentEdge().then((edge) => {
            this.service.getConfig().then(async (config) => {
                // store important variables publically
                this.edge = edge;
                this.config = config;

                this.updateComponent(config);

                // If component is passed
                let channelAddresses: ChannelAddress[] = [];

                // get the channel addresses that should be subscribed
                channelAddresses = this.getChannelAddresses();
                if (this.component != null) {
                    this.component = EdgeConfig.Component.of(config.components[this.component.id]);

                    const channelIds = this.getChannelIds();
                    for (const channelId of channelIds) {
                        channelAddresses.push(new ChannelAddress(this.component.id, channelId));
                    }
                }
                if (channelAddresses.length != 0) {
                    this.edge.subscribeChannels(this.websocket, this.id, channelAddresses);
                }

                // call onCurrentData() with latest data
                edge.currentData.pipe(takeUntil(this.stopOnDestroy)).subscribe((currentData) => {
                    const allComponents = {};
                    for (const channelAddress of channelAddresses) {
                        const ca = channelAddress.toString();
                        allComponents[ca] = currentData.channel[ca];
                    }
                    this.onCurrentData({ allComponents: allComponents });
                });
                this.formGroup = this.getFormGroup();

                // announce initialized
                this.isInitialized = true;

                this.onIsInitialized();
            });
        });
    }

    protected updateComponent(config: EdgeConfig) {
        return;
    }

    protected onIsInitialized() {}

    /**
     * Called on every new data.
     *
     * @param currentData New data for the subscribed Channel-Addresses
     */
    protected onCurrentData(currentData: CurrentData) {}

    /**
     * Gets the component passed into this modal.
     *
     * @returns {@link EdgeConfig.Component} The component passed into this modal
     */
    protected getModalComponent(): EdgeConfig.Component {
        const component = this.component;
        AssertionUtils.assertIsDefined(component);
        return component;
    }

    /** Gets the ChannelAddresses that should be subscribed. */
    protected getChannelAddresses(): ChannelAddress[] {
        return [];
    }

    /** Gets the ChannelIds of the current Component that should be subscribed. */
    protected getChannelIds(): string[] {
        return [];
    }

    /**
     * Gets the FormGroup of the current Component
     *
     * FormControl keys need to directly map to component properties
     */
    protected getFormGroup(): FormGroup | null {
        return null;
    }
}
