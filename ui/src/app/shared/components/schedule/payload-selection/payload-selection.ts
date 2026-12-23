import { ChangeDetectionStrategy, Component, computed, inject, Injector, Input, model, Signal } from "@angular/core";
import { SegmentChangeEventDetail, SegmentValue } from "@ionic/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { JsCalendar } from "../js-calendar-task";
import { PayloadFactory, PayloadInfo } from "../payload-factory";

@Component({
    selector: "oe-schedule-task-payload-selection",
    templateUrl: "./payload-selection.html",
    standalone: true,
    imports: [CommonUiModule],
    providers: [],
    changeDetection: ChangeDetectionStrategy.OnPush,
    styles: [
        `
            .event-type-segment {
                --background: var(--ion-color-light);
            }

            .event-type-button {
                --indicator-color: var(--ion-color-primary);
                text-align: left;
            }

            .event-type-text {
                text-align: left;
            }

            .event-type-button strong {
                font-weight: 600;
                font-size: 1em;
            }

            .event-type-button p {
                font-size: 0.8em;
                line-height: 1.2;
                white-space: normal;
            }
        `,
    ],
})
export class SchedulePayloadSelectionComponent {
    public payload = model.required<JsCalendar.OpenEMSPayload<unknown>>();

    protected payloadInfos?: PayloadInfo[];
    protected readonly selectedKey: Signal<SegmentValue> = computed(
        () => this.payloadFactory.getPayloadKey(this.payload()) as SegmentValue,
    );

    private readonly injector = inject(Injector);

    private _payloadFactory!: PayloadFactory;
    public get payloadFactory(): PayloadFactory {
        return this._payloadFactory;
    }
    @Input({ required: true }) public set payloadFactory(payloadFactory: PayloadFactory) {
        this._payloadFactory = payloadFactory;
        this.payloadInfos = payloadFactory.getPayloadInfos(this.injector);
    }

    protected async onPayloadTypeChange(event: CustomEvent<SegmentChangeEventDetail>) {
        const newPayloadKey = event.detail.value as string;
        if (this.selectedKey() == newPayloadKey) {
            return;
        }

        const createdPayload = this.payloadFactory.createPayload(newPayloadKey);
        this.payload.set(createdPayload);
    }
}
