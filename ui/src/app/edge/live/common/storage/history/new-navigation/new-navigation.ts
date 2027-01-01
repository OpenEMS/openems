import { ChangeDetectionStrategy, Component, computed } from "@angular/core";
import { CommonUiModule } from "src/app/shared/common-ui.module";
import { ComponentsBaseModule } from "src/app/shared/components/components.module";
import { AbstractModal } from "src/app/shared/components/modal/abstractModal";
import { SharedEssModes } from "../../shared/ess-mode";
import { StorageModePriceChartComponent } from "../chart/mode-price-chart";
import { StorageTotalChartComponent } from "../chart/totalchart";

@Component({
    selector: "oe-common-storage-history",
    templateUrl: "./new-navigation.html",
    standalone: true,
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [CommonUiModule, ComponentsBaseModule, StorageTotalChartComponent, StorageModePriceChartComponent],
})
export class CommonStorageHistoryComponent extends AbstractModal {
    private readonly showModeHistory = computed(
        () => SharedEssModes.getActiveSingleController(this.service.currentEdge()?.getConfigSignal()() ?? null) != null,
    );
}
