import { NgModule } from "@angular/core";
import { BottomNavigationBarComponent } from "../shared/components/navigation/bottom-bar/bottom-navigation-bar";
import { TourOverlayComponent } from "../shared/tour/tour-overlay.component";
import { SharedModule } from "./../shared/shared.module";
import { EdgeComponent } from "./edge.component";
import { HistoryModule } from "./history/history.module";
import { LiveModule } from "./live/live.module";

@NgModule({
    declarations: [EdgeComponent],
    imports: [HistoryModule, LiveModule, SharedModule, TourOverlayComponent, BottomNavigationBarComponent],
    exports: [EdgeComponent],
})
export class EdgeModule {}
