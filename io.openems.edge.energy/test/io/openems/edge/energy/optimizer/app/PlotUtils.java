package io.openems.edge.energy.optimizer.app;

import java.awt.BasicStroke;
import java.awt.Color;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.function.Consumer;
import java.util.function.IntFunction;

import javax.swing.JFrame;
import javax.swing.WindowConstants;

import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.axis.ValueAxis;
import org.jfree.chart.plot.CombinedDomainXYPlot;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.StandardXYBarPainter;
import org.jfree.chart.renderer.xy.XYBarRenderer;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.chart.renderer.xy.XYStepRenderer;
import org.jfree.chart.title.TextTitle;
import org.jfree.data.xy.XYBarDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

import com.google.common.collect.ImmutableSortedMap;

import io.openems.edge.controller.evse.cluster.ControllerEvseClusterImpl;
import io.openems.edge.controller.evse.single.Mode;
import io.openems.edge.energy.api.handler.DifferentModes;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.JointModes;
import io.openems.edge.energy.api.handler.DifferentModes.Modes.JointModes.JointMode;
import io.openems.edge.energy.api.handler.EnergyScheduleHandler;
import io.openems.edge.energy.api.simulation.GlobalOptimizationContext;
import io.openems.edge.energy.api.simulation.periods.PeriodDuration;
import io.openems.edge.energy.optimizer.SimulationResult;

public class PlotUtils {

	private PlotUtils() {
	}

	public enum PlotSettings {
		DISABLE, //
		GLOBAL_OPTIMIZATION_CONTEXT, //
		SIMULATION_RESULT, //
	}

	private static final Color COLOR_ESS_CHARGE = new Color(14, 190, 84);
	private static final Color COLOR_ESS_DISCHARGE = new Color(255, 98, 63);
	private static final Color COLOR_ESS_SOC = new Color(189, 195, 199);
	private static final Color COLOR_GRID_BUY = new Color(77, 106, 130);
	private static final Color COLOR_PRICE = new Color(255, 153, 0);
	private static final Color COLOR_GRID_SELL = new Color(91, 92, 214);
	private static final Color COLOR_PROD = new Color(54, 174, 209);
	private static final Color COLOR_CONS = new Color(255, 206, 0);
	private static final Color[] COLORS_MANAGED_CONS = new Color[] { new Color(31, 119, 180), //
			new Color(255, 127, 14), //
			new Color(44, 160, 44), //
			new Color(214, 39, 40), //
			new Color(148, 103, 189), //
			new Color(140, 86, 75), //
			new Color(227, 119, 194), //
			new Color(127, 127, 127), //
			new Color(188, 189, 34), //
			new Color(23, 190, 207) };

	private static final Map<String, Color> ESS_MODE_COLORS = Map.ofEntries(//
			Map.entry("EMERGENCY_CAPACITY_RESERVE", new Color(255, 98, 63)), //
			Map.entry("BALANCING", new Color(18, 184, 224)), //
			Map.entry("CHARGE_FROM_GRID_25", new Color(0, 197, 151)), //
			Map.entry("CHARGE_FROM_GRID_50", new Color(0, 167, 128)), //
			Map.entry("CHARGE_FROM_GRID_75", new Color(0, 137, 105)), //
			Map.entry("CHARGE_FROM_GRID_100", new Color(0, 107, 82)), //
			Map.entry("GRID_BUY_LIMIT", new Color(233, 120, 47)), //
			Map.entry("DELAY_DISCHARGE", new Color(168, 50, 71)), //
			Map.entry("DELAY_CHARGE", new Color(73, 194, 168)), //
			Map.entry("LIMIT_CHARGE", new Color(0, 153, 120)), //
			Map.entry("GRID_SELL_LIMIT", new Color(107, 77, 255)), //
			Map.entry("DISCHARGE_CONSUMPTION", new Color(230, 69, 107)), //
			Map.entry("DISCHARGE_TO_GRID", new Color(168, 85, 247)), //
			Map.entry("FORCE_CHARGE", new Color(34, 197, 94)), //
			Map.entry("FORCE_DISCHARGE", new Color(220, 38, 38)));

	private static final Map<String, Color> EVSE_MODE_COLORS = Map.of("ZERO", new Color(0, 0, 0), //
			"MINIMUM", new Color(0, 204, 204), //
			"SURPLUS", new Color(51, 102, 0), //
			"FORCE", new Color(218, 120, 8));

	// private static final Map<String, Color> HEAT_MODE_COLORS = Map.of(//
	// "OFF", new Color(128, 128, 128), //
	// "FAST_HEAT", new Color(255, 0, 0), //
	// "SURPLUS", new Color(255, 153, 0));//

	protected static void plotGlobalOptimizationContext(GlobalOptimizationContext goc) {
		final var domainAxis = new DateAxis("Time");
		domainAxis.setDateFormatOverride(new SimpleDateFormat("HH:mm"));

		final var consumptionSeries = new XYSeries("Consumption");
		final var consumptionAdjustedSeries = new XYSeries("Consumption (adjusted)");
		final var gridBuyPriceSeries = new XYSeries("Grid-Buy Price");
		final var gridBuyPriceNormalizedSeries = new XYSeries("Grid-Buy Price (normalized)");

		for (var p : goc.periods().stream().toList()) {
			final long t = p.time().toInstant().toEpochMilli();
			final IntFunction<Integer> toPower = p.duration()::convertEnergyToPower;

			p.data().consumption().ifPresent(consumption -> {
				consumptionSeries.add(t, toPower.apply(consumption.actual()));
				consumptionAdjustedSeries.add(t, toPower.apply(consumption.riskAdjusted()));
			});
			p.data().gridBuyPrice().ifPresent(gridBuyPrice -> {
				gridBuyPriceSeries.add(t, gridBuyPrice.actual() / 10.);
				gridBuyPriceNormalizedSeries.add(t, gridBuyPrice.normalized());
			});
		}

		final var axisPower = new NumberAxis("Power [W]");
		final var powerMinMax = getGlobalMinMax(consumptionSeries, consumptionAdjustedSeries);
		axisPower.setRange(powerMinMax.min(), powerMinMax.max() * 1.05);

		final var axisPrice = new NumberAxis("Price [ct/kWh]");

		final var axisPriceNormalized = new NumberAxis("Price (normalized)");
		axisPriceNormalized.setRange(0., 1.05);

		final var subplots = List.of(
				// Consumption Plot
				new XyPlotBuilder()//
						.addDataset(axisPower, ds -> {
							ds.addSeries(consumptionSeries, COLOR_CONS);
							ds.addSeries(consumptionAdjustedSeries, COLOR_CONS, true);
						})//
						.build(), //

				// Price Plot
				new XyPlotBuilder()//
						.addDataset(axisPrice, ds -> {
							ds.addSeries(gridBuyPriceSeries, COLOR_PRICE);
						}, true)//
						.addDataset(axisPriceNormalized, ds -> {
							ds.addSeries(gridBuyPriceNormalizedSeries, COLOR_PRICE, true);
						}, true)//
						.build());

		final var combinedPlot = combine(domainAxis, subplots);

		final var chart = new JFreeChart("GlobalOptimizationContext", JFreeChart.DEFAULT_TITLE_FONT, combinedPlot,
				true);
		showChartInJFrame(new ChartPanel(chart), "GlobalOptimizationContext");
	}

	protected static void plotSimulationResult(GlobalOptimizationContext goc, SimulationResult sr) {
		final var essCapacity = goc.ess().totalEnergy() / 100f;
		final IntFunction<Integer> toPower = PeriodDuration.QUARTER::convertEnergyToPower;

		final var domainAxis = new DateAxis("Time");
		domainAxis.setDateFormatOverride(new SimpleDateFormat("HH:mm"));

		final var curtailedProductionSeries = new XYSeries("Production (curtailed)");
		final var rawProductionSeries = new XYSeries("Production (raw)");
		final var unmanagedConsumptionSeries = new XYSeries("Consumption (unmanaged)");
		final Map<String, XYSeries> managedConsumptionSeriesMap = new HashMap<>();
		final var essChargeSeries = new XYSeries("ESS Charge");
		final var essDischargeSeries = new XYSeries("ESS Discharge");
		final var essSocSeries = new XYSeries("SoC");
		final var gridBuySeries = new XYSeries("Grid Buy");
		final var gridSellSeries = new XYSeries("Grid Sell");
		final var gridBuyPriceSeries = new XYSeries("Grid-Buy Price");
		final var gridSellPriceSeries = new XYSeries("Grid-Sell Price");

		final var gridBuyCosts = new DoubleAdder();
		final var gridSellRevenue = new DoubleAdder();
		for (var entry : sr.periods().entrySet()) {
			final long t = entry.getKey().toInstant().toEpochMilli();

			final var p = entry.getValue();
			final var ef = p.energyFlow();

			final int prod = toPower.apply(ef.getProduction());
			final int excessProd = toPower.apply(ef.getExcessProduction());
			final int cons = toPower.apply(ef.getUnmanagedConsumption());
			final int ess = toPower.apply(ef.getEss());
			final int grid = toPower.apply(ef.getGrid());

			curtailedProductionSeries.add(t, prod);
			rawProductionSeries.add(t, prod + excessProd);
			unmanagedConsumptionSeries.add(t, cons);

			for (var managedConsumptionEntry : ef.getManagedConsumptions().entrySet()) {
				var series = managedConsumptionSeriesMap.computeIfAbsent(managedConsumptionEntry.getKey(),
						n -> new XYSeries("Consumption (%s)".formatted(n)));
				series.add(t, toPower.apply(managedConsumptionEntry.getValue()));
			}

			essChargeSeries.add(t, ess < 0 ? -ess : 0);
			essDischargeSeries.add(t, ess > 0 ? ess : 0);

			essSocSeries.add(t, p.essInitialEnergy() / essCapacity);

			gridBuySeries.add(t, grid > 0 ? grid : 0);
			gridSellSeries.add(t, grid < 0 ? -grid : 0);

			p.period().data().gridBuyPrice().ifPresent(gridBuyPrice -> {
				final double actualPrice = gridBuyPrice.actual() / 10.;
				gridBuyPriceSeries.add(t, actualPrice);
				if (grid > 0) {
					gridBuyCosts.add((ef.getGrid() / 1000.) * actualPrice);
				}
			});
			p.period().data().gridSellPrice().ifPresent(gridSellPrice -> {
				final double actualPrice = gridSellPrice.actual() / 10.;
				gridSellPriceSeries.add(t, actualPrice);
				if (grid < 0) {
					gridSellRevenue.add((-ef.getGrid() / 1000.) * actualPrice);
				}
			});
		}

		final var axisPower = new NumberAxis("W");
		final var powerMinMax = getGlobalMinMax(essChargeSeries, essDischargeSeries, gridBuySeries, gridSellSeries,
				curtailedProductionSeries, rawProductionSeries, unmanagedConsumptionSeries);
		axisPower.setRange(powerMinMax.min(), powerMinMax.max() * 1.05);

		final var axisPercentage = new NumberAxis("%");
		axisPercentage.setRange(0., 100. * 1.05);

		final var axisPrice = new NumberAxis("ct/kWh");
		final var priceMinMax = getGlobalMinMax(gridBuyPriceSeries, gridSellPriceSeries);
		axisPrice.setRange(0., priceMinMax.max() * 1.05);

		final var subplots = new ArrayList<>(List.of(
				// ESS Plot
				new XyPlotBuilder()//
						.addDataset(axisPower, ds -> {
							ds.addSeries(essChargeSeries, COLOR_ESS_CHARGE);
							ds.addSeries(essDischargeSeries, COLOR_ESS_DISCHARGE);
						})//
						.addDataset(axisPercentage, ds -> {
							ds.addSeries(essSocSeries, COLOR_ESS_SOC, true);
						})//
						.build(), //

				// Grid Buy Plot
				new XyPlotBuilder()//
						.addDataset(axisPower, ds -> {
							ds.addSeries(gridBuySeries, COLOR_GRID_BUY);
						})//
						.addDataset(axisPrice, ds -> {
							ds.addSeries(gridBuyPriceSeries, COLOR_PRICE);
						}, true)//
						.build(), //

				// Prod Cons Plot
				new XyPlotBuilder()//
						.addDataset(axisPower, ds -> {
							ds.addSeries(curtailedProductionSeries, COLOR_PROD);
							ds.addSeries(rawProductionSeries, COLOR_PROD, true);
							ds.addSeries(unmanagedConsumptionSeries, COLOR_CONS);
							int managedConsumptionIndex = 0;
							for (var managedSeries : managedConsumptionSeriesMap.values()) {
								ds.addSeries(managedSeries,
										COLORS_MANAGED_CONS[managedConsumptionIndex % COLORS_MANAGED_CONS.length]);
								managedConsumptionIndex++;
							}
						})//
						.build(), //

				// Grid Sell Plot
				new XyPlotBuilder()//
						.addDataset(axisPower, ds -> {
							ds.addSeries(gridSellSeries, COLOR_GRID_SELL);
						})//
						.addDataset(axisPrice, ds -> {
							ds.addSeries(gridSellPriceSeries, COLOR_PRICE, true);
						}, true)//
						.build() //
		));

		subplots.addAll(buildModePlots(sr));

		final var combinedPlot = combine(domainAxis, subplots);

		final var chart = new JFreeChart("Simulation Result", JFreeChart.DEFAULT_TITLE_FONT, combinedPlot, true);
		chart.addSubtitle(new TextTitle(String.format("Grid-Buy Costs: %.2f €, Grid-Sell Revenue: %.2f €",
				gridBuyCosts.doubleValue() / 100.0, gridSellRevenue.doubleValue() / 100.0)));
		showChartInJFrame(new ChartPanel(chart), "Simulation Result");
	}

	private static class XyPlotBuilder {

		private final XYPlot plot = new XYPlot();
		private int datasetIndex = 0;

		public XyPlotBuilder addDataset(NumberAxis axis, Consumer<DatasetBuilder> config) {
			return this.addDataset(axis, config, false);
		}

		public XyPlotBuilder addDataset(NumberAxis axis, Consumer<DatasetBuilder> config, boolean stepped) {
			final var ds = new XYSeriesCollection();
			final var renderer = stepped //
					? new XYStepRenderer() //
					: new XYLineAndShapeRenderer(true, false);

			final var builder = new DatasetBuilder(ds, renderer);
			config.accept(builder);

			this.plot.setDataset(this.datasetIndex, ds);
			this.plot.setRenderer(this.datasetIndex, renderer);
			this.plot.setRangeAxis(this.datasetIndex, axis);
			this.plot.mapDatasetToRangeAxis(this.datasetIndex, this.datasetIndex);

			this.datasetIndex++;
			return this;
		}

		public XYPlot build() {
			return this.plot;
		}

		public static class DatasetBuilder {

			private final XYSeriesCollection ds;
			private final XYLineAndShapeRenderer renderer;

			public DatasetBuilder(XYSeriesCollection ds, XYLineAndShapeRenderer renderer) {
				this.ds = ds;
				this.renderer = renderer;
			}

			public DatasetBuilder addSeries(XYSeries series, Color color) {
				return this.addSeries(series, color, false);
			}

			public DatasetBuilder addSeries(XYSeries series, Color color, boolean dashed) {
				final int idx = this.ds.getSeriesCount();
				this.ds.addSeries(series);

				this.renderer.setSeriesPaint(idx, color);

				if (dashed) {
					this.renderer.setSeriesStroke(idx, new BasicStroke(//
							2.0f, //
							BasicStroke.CAP_BUTT, //
							BasicStroke.JOIN_BEVEL, //
							0, new float[] { 5.0f, 5.0f }, 0));
				} else {
					this.renderer.setSeriesStroke(idx, new BasicStroke(2.0f));
				}

				return this;
			}
		}
	}

	private static MinMax getGlobalMinMax(XYSeries... series) {
		double min = Double.POSITIVE_INFINITY;
		double max = Double.NEGATIVE_INFINITY;

		for (var s : series) {
			for (int i = 0; i < s.getItemCount(); i++) {
				double y = s.getY(i).doubleValue();
				min = Math.min(min, y);
				max = Math.max(max, y);
			}
		}

		if (!Double.isFinite(min)) {
			min = 0;
		}
		if (!Double.isFinite(max)) {
			max = 1;
		}
		if (min == max) {
			max = min + 1;
		}

		return new MinMax(min, max);
	}

	private record MinMax(Double min, Double max) {
	}

	private static List<XYPlot> buildModePlots(SimulationResult sr) {
		var subplots = new ArrayList<XYPlot>();

		for (var schEntry : sr.schedules().entrySet()) {
			if (schEntry.getKey().getParentFactoryPid().startsWith("Controller.Ess")) {
				subplots.add(buildModePlot("ESS", buildEssSeries(sr, schEntry.getKey(), schEntry.getValue()),
						ESS_MODE_COLORS));
			} else if (schEntry.getKey().getParentFactoryPid().equals(ControllerEvseClusterImpl.COMPONENT_NAME)) {
				var componentIds = getComponentIdsFromEvseModes(schEntry.getKey());
				for (var componentId : componentIds) {
					subplots.add(buildModePlot(componentId,
							buildEvseSeries(sr, schEntry.getKey(), schEntry.getValue(), componentId),
							EVSE_MODE_COLORS));
				}
			}

			// buildModePlot(sr, HEAT_MODE_COLORS), //
		}

		return subplots;
	}

	@SuppressWarnings("unchecked")
	private static List<String> getComponentIdsFromEvseModes(EnergyScheduleHandler.WithDifferentModes scheduleKey) {
		return scheduleKey.modes().streamAll() //
				.map(x -> (JointModes.JointMode<Mode>) x.mode()) //
				.map(m -> m.submodes()) //
				.flatMap(x -> x.entrySet().stream()) //
				.map(Map.Entry::getKey) //
				.distinct() //
				.toList();
	}

	private static LinkedHashMap<String, XYSeries> buildEssSeries(SimulationResult sr,
			EnergyScheduleHandler.WithDifferentModes scheduleKey, //
			ImmutableSortedMap<ZonedDateTime, DifferentModes.Period.Transition> schedule) {

		final var seriesMap = new LinkedHashMap<String, XYSeries>();
		ESS_MODE_COLORS.keySet().forEach(m -> seriesMap.put(m, new XYSeries(m)));

		for (var periodEntry : sr.periods().entrySet()) {
			final var time = periodEntry.getKey();
			final var timeInMillis = time.toInstant().toEpochMilli();
			var transition = schedule.get(time);

			String modeName = transition != null ? scheduleKey.modes().getAsString(transition.modeIndex()) : null;
			for (var e : seriesMap.entrySet()) {
				e.getValue().add(timeInMillis, e.getKey().equals(modeName) ? 1. : 0.);
			}
		}

		return seriesMap;
	}

	private static LinkedHashMap<String, XYSeries> buildEvseSeries(SimulationResult sr, //
			EnergyScheduleHandler.WithDifferentModes scheduleKey, //
			ImmutableSortedMap<ZonedDateTime, DifferentModes.Period.Transition> schedule, String componentId) {

		final var seriesMap = new LinkedHashMap<String, XYSeries>();
		EVSE_MODE_COLORS.keySet().forEach(m -> seriesMap.put(m, new XYSeries(m)));

		for (var periodEntry : sr.periods().entrySet()) {
			final var time = periodEntry.getKey();
			final var timeInMillis = time.toInstant().toEpochMilli();

			String modeName = null;
			var transition = schedule.get(time);
			if (transition != null) {
				@SuppressWarnings("unchecked")
				var modes = (JointMode<Mode>) scheduleKey.modes().get(transition.modeIndex());

				var mode = modes.getMode(componentId);
				if (mode != null) {
					modeName = mode.name();
				}
			}

			for (var e : seriesMap.entrySet()) {
				e.getValue().add(timeInMillis, e.getKey().equals(modeName) ? 1. : 0.);
			}
		}

		return seriesMap;
	}

	private static XYPlot buildModePlot(String label, LinkedHashMap<String, XYSeries> series,
			Map<String, Color> modeColors) {
		final var dataset = new XYSeriesCollection();
		series.values().forEach(dataset::addSeries);

		final var barDataset = new XYBarDataset(dataset, Duration.ofMinutes(15).toMillis());

		final var renderer = new XYBarRenderer();
		renderer.setBarPainter(new StandardXYBarPainter());
		renderer.setShadowVisible(false);

		int idx = 0;
		for (String m : modeColors.keySet()) {
			renderer.setSeriesPaint(idx++, modeColors.get(m));
		}

		final var axis = new NumberAxis(label);
		axis.setRange(0., 1.);
		axis.setTickMarksVisible(false);
		axis.setAxisLineVisible(false);
		axis.setTickLabelsVisible(false);

		return new XYPlot(barDataset, null, axis, renderer);
	}

	private static CombinedDomainXYPlot combine(ValueAxis domainAxis, List<XYPlot> subplots) {
		final var cp = new CombinedDomainXYPlot(domainAxis);
		subplots.forEach(cp::add);
		cp.setGap(10.0);
		return cp;
	}

	private static void showChartInJFrame(ChartPanel chartPanel, String title) {
		final var frame = new JFrame(title);
		frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
		frame.setContentPane(chartPanel);
		frame.pack();
		frame.setLocationRelativeTo(null);
		frame.setVisible(true);
	}
}
