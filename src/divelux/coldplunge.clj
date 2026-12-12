(ns divelux.coldplunge
  "Cold plunge math: ice needed to cool a tub, tub volume and fill line,
  and chiller electricity cost by U.S. state. No dependencies.

  Same formulas as the free calculators at https://diveluxwellness.com/tools/
  and the npm package cold-plunge-calc. Estimates only, not medical advice."
  (:require [clojure.java.io :as io]
            [clojure.string :as str]))

(def default-loss
  "Extra heat allowance (fraction) for tub walls, air and the person in the water."
  0.20)

(def days-per-month 30.4)

(def ^:private gal-l 3.785411784)
(def ^:private lb-kg 0.45359237)
(def ^:private in3-per-gal 231.0)
(def ^:private lb-per-gal 8.345)
(def ^:private c-water 4.18)
(def ^:private c-ice 2.05)
(def ^:private l-fusion 333.55)
(def ^:private kj-per-btu 1.05506)

(defn f->c "Fahrenheit to Celsius." [f] (/ (* (- f 32.0) 5.0) 9.0))
(defn c->f "Celsius to Fahrenheit." [c] (+ (/ (* c 9.0) 5.0) 32.0))

(defn- require! [ok msg]
  (when-not ok (throw (IllegalArgumentException. ^String msg))))

(defn ice-needed
  "Ice to cool `volume` of water from `start` to `target`.
  `units` is :us (gallons, °F, result in lb) or :metric (liters, °C, result in kg).
  Options: :loss (default 0.20), :ice-temp (default 25 °F / -3.9 °C, same units).
  Returns {:ice :heat-kj :heat-btu :water-rise :below-ice-limit?}."
  ([volume start target units] (ice-needed volume start target units {}))
  ([volume start target units {:keys [loss ice-temp] :or {loss default-loss}}]
   (let [us? (= units :us)
         _ (require! (pos? volume) "volume must be positive")
         t1 (if us? (f->c start) start)
         t2 (if us? (f->c target) target)
         _ (require! (< t2 t1) "target must be colder than the starting water")
         ti (min 0.0 (cond (nil? ice-temp) (f->c 25.0) us? (f->c ice-temp) :else (double ice-temp)))
         water (if us? (* volume gal-l) (double volume))
         heat (* water c-water (- t1 t2) (+ 1.0 (max 0.0 loss)))
         kg (/ heat (+ (* c-ice (- 0.0 ti)) l-fusion (* c-water (max t2 0.0))))]
     {:ice (if us? (/ kg lb-kg) kg)
      :heat-kj heat
      :heat-btu (/ heat kj-per-btu)
      :water-rise (if us? (/ kg gal-l) kg)
      :below-ice-limit? (<= t2 0.5)})))

(defn bags
  "Whole bags of `bag-size` (lb or kg) needed for the :ice in `result`."
  [result bag-size]
  (require! (pos? bag-size) "bag size must be positive")
  (long (Math/ceil (/ (:ice result) bag-size))))

(defn tub-volume
  "Tub volume and fill line. `shape` is :round (length = diameter), :rect or :oval.
  Inches/lb for :us, centimeters/kg for :metric.
  Returns {:brim :fill :fill-depth :displaced :water-weight :floor-load :overflow?}."
  [{:keys [shape height water-depth length width body-weight units]
    :or {width 0 body-weight 0 units :us}}]
  (let [us? (= units :us)
        area (case shape
               :round (/ (* Math/PI length length) 4.0)
               :rect (* length width)
               :oval (/ (* Math/PI length width) 4.0))
        _ (require! (and (pos? area) (pos? height) (pos? water-depth)) "dimensions must be positive")
        per (if us? in3-per-gal 1000.0)
        displaced (if us? (/ (* 0.9 body-weight) lb-per-gal) (* 0.9 body-weight))
        fill (- (/ (* area water-depth) per) displaced)
        _ (require! (pos? fill) "water depth is too low for this body weight")
        weight (if us? (* fill lb-per-gal) fill)]
    {:brim (/ (* area height) per)
     :fill fill
     :fill-depth (/ (* fill per) area)
     :displaced displaced
     :water-weight weight
     :floor-load (/ (+ weight body-weight) (if us? (/ area 144.0) (/ area 10000.0)))
     :overflow? (> water-depth height)}))

(def state-rates
  "Residential electricity price by state, cents per kWh (EIA Electric Power Monthly, Table 5.6.A)."
  (with-open [r (io/reader (io/resource "divelux/coldplunge/rates.tsv"))]
    (into (array-map)
          (for [l (line-seq r) :when (not (str/starts-with? l "#"))
                :let [[k v] (str/split l #"\t")]]
            [k (Double/parseDouble v)]))))

(defn state-rate "Cents per kWh for a state name, e.g. \"California\"." [state]
  (let [v (get state-rates state)]
    (require! (some? v) (str "unknown state: " state))
    v))

(defn chiller-cost
  "Electricity cost of a chiller drawing `watts` for `hours-per-day` at `cents-per-kwh`
  (a number, or a state name string). Returns {:kwh-day :kwh-month :cost-month :cost-year :cents-per-kwh}."
  [watts hours-per-day cents-per-kwh]
  (require! (and (pos? watts) (<= 0 hours-per-day 24)) "watts must be positive and hours between 0 and 24")
  (let [c (if (string? cents-per-kwh) (state-rate cents-per-kwh) (double cents-per-kwh))
        day (/ (* watts hours-per-day) 1000.0)]
    {:kwh-day day
     :kwh-month (* day days-per-month)
     :cost-month (/ (* day days-per-month c) 100.0)
     :cost-year (/ (* day 365.0 c) 100.0)
     :cents-per-kwh c}))
