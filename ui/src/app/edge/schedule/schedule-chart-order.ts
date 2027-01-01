import { computed, Signal, signal } from "@angular/core";
import { FormControl, FormGroup } from "@angular/forms";
import { FormUtils } from "src/app/shared/utils/form/form.utils";
import { environment } from "src/environments";
import { ScheduleChartFilterOption } from "./schedule-chart-filter";

export type ScheduleViewModel = {
    hiddenCharts: string[];
};

export class ScheduleChartOrder {
    public readonly hiddenCharts: Signal<string[]>;
    public readonly order: Signal<string[]>;
    public readonly isReordering: Signal<boolean>;
    public readonly hasCustomOrder: Signal<boolean>;

    private readonly _hiddenCharts = signal<string[]>([]);
    private readonly _order = signal<string[]>([]);
    private readonly _isReordering = signal<boolean>(false);

    constructor(private readonly getForm?: () => FormGroup) {
        this.hiddenCharts = this._hiddenCharts.asReadonly();
        this.order = this._order.asReadonly();
        this.isReordering = this._isReordering.asReadonly();
        this.hasCustomOrder = computed(() => this._order().length > 0);
    }

    public createFormGroup(): FormGroup {
        return new FormGroup({
            hiddenCharts: new FormControl<string[]>(this._hiddenCharts(), { nonNullable: true }),
        });
    }

    public isHidden(id: string, model?: ScheduleViewModel): boolean {
        if (!environment.debugMode) {
            return false;
        }
        return (model?.hiddenCharts ?? this._hiddenCharts()).includes(id);
    }

    public applyOrder<T extends { id: string }>(sections: T[]): T[] {
        const order = this._order();
        if (order.length === 0) {
            return sections;
        }

        const sectionById = new Map(sections.map((section) => [section.id, section]));
        const ordered: T[] = [];
        for (const id of order) {
            const section = sectionById.get(id);
            if (section != null) {
                ordered.push(section);
                sectionById.delete(id);
            }
        }
        ordered.push(...sectionById.values());
        return ordered;
    }

    public toggleHidden(id: string): string[] {
        const current = this._hiddenCharts();
        const next = current.includes(id) ? current.filter((chartId) => chartId !== id) : [...current, id];
        this._hiddenCharts.set(next);
        this.syncHiddenChartsControl(next);
        return next;
    }

    public reorder(orderedIds: string[]): void {
        this._order.set(orderedIds);
    }

    public toggleReordering(): void {
        this._isReordering.update((open) => !open);
    }

    public reset(): void {
        this._hiddenCharts.set([]);
        this._order.set([]);
        this.syncHiddenChartsControl([]);
    }

    public createFilterInputs(charts: ScheduleChartFilterOption[]): Record<string, unknown> {
        return {
            charts,
            hiddenCharts: this.hiddenCharts,
            isReordering: this.isReordering,
            hasCustomOrder: this.hasCustomOrder,
            onToggle: (id: string) => this.toggleHidden(id),
            onReorder: (orderedIds: string[]) => this.reorder(orderedIds),
            onToggleReorder: () => this.toggleReordering(),
            onReset: () => this.reset(),
        };
    }

    private syncHiddenChartsControl(hiddenCharts: string[]): void {
        const form = this.getForm?.();
        if (form != null) {
            FormUtils.findFormControlSafely(form, "hiddenCharts")?.setValue(hiddenCharts);
        }
    }
}
