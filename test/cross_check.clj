;; Compares divelux.coldplunge with 9,000 cases produced by the npm package cold-plunge-calc.
(require '[divelux.coldplunge :as cp] '[clojure.string :as str])
(def checks (atom 0))
(doseq [line (str/split-lines (slurp (first *command-line-args*)))]
  (let [f (str/split line #"\t")
        n #(Double/parseDouble (nth f %))
        same (fn [got i] (swap! checks inc)
               (let [g (double (cond (true? got) 1 (false? got) 0 :else got))]
                 (when (> (Math/abs (- g (n i))) (* 1e-9 (max 1.0 (Math/abs g))))
                   (throw (ex-info "mismatch" {:got g :line line})))))
        u (if (and (not= (f 0) "ch") (= (f 4) "1")) :us :metric)]
    (case (f 0)
      "ice" (let [r (cp/ice-needed (n 1) (n 2) (n 3) u {:loss (n 5)})]
              (same (:ice r) 8) (same (:heat-kj r) 9) (same (:heat-btu r) 10) (same (:water-rise r) 11)
              (same (:below-ice-limit? r) 12)
              (when (pos? (n 6)) (same (cp/bags r (n 6)) 13)))
      "tub" (let [s (keyword (f 1))
                  r (cp/tub-volume {:shape s :height (n 2) :water-depth (n 3)
                                    :length (if (= s :round) (n 5) (n 6)) :width (n 7) :body-weight (n 8) :units u})]
              (same (:brim r) 9) (same (:fill r) 10) (same (:fill-depth r) 11) (same (:displaced r) 12)
              (same (:water-weight r) 13) (same (:floor-load r) 14) (same (:overflow? r) 15))
      "ch" (let [r (cp/chiller-cost (n 1) (n 2) (f 3))]
             (same (:kwh-day r) 4) (same (:kwh-month r) 5) (same (:cost-month r) 6) (same (:cost-year r) 7)
             (same (:cents-per-kwh r) 8)))))
(assert (= 52 (count cp/state-rates)))
(println @checks "checks ok")
