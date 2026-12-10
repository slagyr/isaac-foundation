(ns bb.test-timeout-spec
  (:require
    [bb.test-timeout :as sut]
    [speclj.core :refer :all]
    [speclj.reporting :as reporting]))

(describe "test timeout progress"
  (it "counts a passing reporter event but not an incidental printed period"
    (let [progress (atom 0)
          writer (#'sut/progress-writer (java.io.StringWriter.) progress)
          reporter (sut/-counting-reporter progress)]
      (.write writer "unrelated.output.")
      (with-out-str (reporting/report-pass reporter nil))
      (should= 1 @progress)))

  )
