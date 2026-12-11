import { ChangeDetectionStrategy, Component, computed, inject, Input, ModelSignal, signal } from "@angular/core";
import { RangeChangeEventDetail } from "@ionic/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { Formatter } from "src/app/shared/components/shared/formatter";
import { RouteService } from "src/app/shared/service/route/route.service";
import { Service } from "src/app/shared/service/service";
import { EvseSmartPayload } from "./evse-payloads";

@Component({
    templateUrl: "./smart.html",
    changeDetection: ChangeDetectionStrategy.OnPush,
    imports: [CommonUiModule],
    styles: [
        `
            .smart-energy-description,
            .smart-capacity-error {
                --min-height: 0;
                --padding-top: 0;
                --padding-bottom: 4px;
            }

            .smart-capacity-range {
                flex: 0 1 20rem;
                width: 50%;
                overflow: visible;
            }

            .smart-capacity-row {
                padding-top: 13px;
                overflow: visible;
            }

            .smart-capacity-row::part(native) {
                overflow: visible;
            }
        `,
    ],
})
export class EvseSmartPayloadComponent {
    @Input({ required: true }) public payload!: ModelSignal<EvseSmartPayload>;

    protected readonly batteryCapacity = computed<number | null>(() => {
        const componentId = this.routeService.getRouteParam<string>("componentId");
        const config = this.service.currentEdge()?.getConfigSignal()();

        if (componentId == null || config == null) {
            return null;
        }

        const vehicle = config.getComponentFromOtherComponentsProperty(componentId, "electricVehicle.id");
        const capacity = Number(vehicle?.getPropertyFromComponent<number>("capacity"));
        return Number.isFinite(capacity) && capacity > 0 ? capacity : null;
    });

    private readonly percentage = computed<number | null>(() => {
        this.inputRevision();
        const capacity = this.batteryCapacity();
        const whToCharge = this.payload().value?.whToCharge;
        if (capacity == null || whToCharge == null) {
            return null;
        }
        return Math.min(100, Math.max(1, Math.round((whToCharge / capacity) * 100)));
    });

    private readonly energyEquivalent = computed<string | null>(() => {
        this.inputRevision();
        const whToCharge = this.payload().value?.whToCharge;
        return whToCharge != null && whToCharge > 0
            ? Formatter.FORMAT_KILO_WATT_HOURS(whToCharge / 1000, "1.0-1")
            : null;
    });

    private readonly totalBatteryCapacity = computed<string | null>(() => {
        const capacity = this.batteryCapacity();
        return capacity == null ? null : Formatter.FORMAT_KILO_WATT_HOURS(capacity / 1000, "1.0-1");
    });

    private readonly routeService = inject(RouteService);
    private readonly service = inject(Service);
    private readonly inputRevision = signal(0);

    private readonly percentagePinFormatter = (value: number) => `${value}%`;

    private handlePercentageChange(event: CustomEvent<RangeChangeEventDetail>): void {
        const percentage = Number(event.detail.value);
        const batteryCapacity = this.batteryCapacity();
        const whToCharge =
            batteryCapacity != null && Number.isFinite(percentage) && percentage >= 1 && percentage <= 100
                ? Math.round((batteryCapacity * percentage) / 100)
                : null;
        this.payload.update((el) => {
            const payloadClass = el.value?.class ?? "Smart";
            el.setValue(whToCharge != null ? { class: payloadClass, whToCharge } : { class: payloadClass });
            return el;
        });
        this.inputRevision.update((revision) => revision + 1);
    }
}
