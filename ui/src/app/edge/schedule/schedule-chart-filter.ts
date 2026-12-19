import { ChangeDetectionStrategy, Component, computed, input, Signal } from "@angular/core";
import { IonicModule, ItemReorderCustomEvent } from "@ionic/angular";
import { TranslateModule } from "@ngx-translate/core";

export type ScheduleChartFilterOption = {
    id: string;
    name: string;
};

@Component({
    selector: "oe-schedule-chart-filter",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.OnPush,
    imports: [IonicModule, TranslateModule],
    template: `
        <ion-card>
            <ion-note>
                {{ "GENERAL.VISIBLE_FOR_ADMINS_ONLY" | translate }}
            </ion-note>
            <ion-item lines="none">
                <ion-icon slot="start" name="swap-vertical-outline" color="primary"></ion-icon>
                <ion-label>{{ "ORDER.SORTING" | translate }}</ion-label>
                <ion-badge slot="end" color="primary">{{ visibleCount() }} / {{ charts().length }}</ion-badge>
                @if (hasCustomState()) {
                    <ion-button slot="end" fill="clear" size="small" color="medium" (click)="onReset()()">
                        <ion-icon slot="start" name="refresh-outline"></ion-icon>
                        {{ "GENERAL.RESET" | translate }}
                    </ion-button>
                }
                <ion-button
                    slot="end"
                    [fill]="isReordering()() ? 'solid' : 'outline'"
                    size="small"
                    color="primary"
                    [attr.aria-expanded]="isReordering()()"
                    (click)="onToggleReorder()()"
                >
                    <ion-icon slot="start" name="swap-vertical-outline"></ion-icon>
                    {{ "ORDER.SORTING" | translate }}
                    <ion-icon
                        slot="end"
                        [name]="isReordering()() ? 'chevron-up-outline' : 'chevron-down-outline'"
                    ></ion-icon>
                </ion-button>
            </ion-item>

            @if (isReordering()()) {
                <ion-list lines="inset">
                    <ion-reorder-group [disabled]="false" (ionItemReorder)="handleReorder($event)">
                        @for (chart of charts(); track chart.id; let i = $index) {
                            @let hidden = isHidden(chart.id);
                            <ion-item>
                                <ion-badge slot="start" [color]="hidden ? 'medium' : 'primary'">{{ i + 1 }}</ion-badge>
                                <ion-button
                                    slot="start"
                                    fill="clear"
                                    size="small"
                                    [color]="hidden ? 'medium' : 'primary'"
                                    [attr.aria-pressed]="!hidden"
                                    (click)="onToggle()(chart.id)"
                                >
                                    <ion-icon
                                        slot="icon-only"
                                        [name]="hidden ? 'eye-off-outline' : 'eye-outline'"
                                    ></ion-icon>
                                </ion-button>
                                <ion-label [color]="hidden ? 'medium' : undefined">{{ chart.name }}</ion-label>
                                <ion-reorder slot="end">
                                    <ion-icon name="reorder-three-outline" size="large"></ion-icon>
                                </ion-reorder>
                            </ion-item>
                        }
                    </ion-reorder-group>
                </ion-list>
            }
        </ion-card>
    `,
})
export class ScheduleChartFilterComponent {
    public readonly charts = input.required<ScheduleChartFilterOption[]>();
    public readonly hiddenCharts = input.required<Signal<string[]>>();
    public readonly isReordering = input.required<Signal<boolean>>();
    public readonly hasCustomOrder = input<Signal<boolean>>();
    public readonly onToggle = input.required<(id: string) => void>();
    public readonly onReorder = input.required<(orderedIds: string[]) => void>();
    public readonly onToggleReorder = input.required<() => void>();
    public readonly onReset = input.required<() => void>();

    private readonly visibleCount = computed(() => {
        const hidden = this.hiddenCharts()();
        return this.charts().filter((chart) => !hidden.includes(chart.id)).length;
    });

    private readonly hasCustomState = computed(() => {
        const hasHidden = this.hiddenCharts()().length > 0;
        const customOrder = this.hasCustomOrder()?.() ?? false;
        return hasHidden || customOrder;
    });

    private isHidden(id: string): boolean {
        return this.hiddenCharts()().includes(id);
    }

    private handleReorder(event: ItemReorderCustomEvent): void {
        const ids = this.charts().map((chart) => chart.id);
        const reordered = event.detail.complete(ids) as string[];
        this.onReorder()(reordered);
    }
}
