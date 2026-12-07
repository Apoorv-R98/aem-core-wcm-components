/*
 * Copyright 2026 Adobe. All rights reserved.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations under the License.
 */
module.exports = function(config) {
    config.set({
        frameworks: ["jasmine"],
        files: [
            {pattern: "src/content/jcr_root/apps/core/wcm/components/contentaisearch/v2/contentaisearch/clientlibs/site/js/contentaisearch.js", included: false},
            "test/passages/PassageEnrichmentTest.js"
        ],
        browsers: ["ChromeHeadless"],
        singleRun: true,
        autoWatch: false,
        hostname: "127.0.0.1",
        listenAddress: "127.0.0.1",
        port: 9877,
        reporters: ["dots"]
    });
};
