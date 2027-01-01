import { CommonModule } from "@angular/common";
import { NgModule } from "@angular/core";
import { IonicModule } from "@ionic/angular";
import { TranslatePipe } from "@ngx-translate/core";

@NgModule({
    imports: [CommonModule, IonicModule, TranslatePipe],
    exports: [CommonModule, IonicModule, TranslatePipe],
})
export class CommonUiModule {}
