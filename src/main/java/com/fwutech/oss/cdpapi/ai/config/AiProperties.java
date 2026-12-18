package com.fwutech.oss.cdpapi.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;

@ConfigurationProperties(prefix = "cdp.ai")
public class AiProperties {

    private boolean enabled = true;
    private String provider = "ollama";
    private Ollama ollama = new Ollama();

    public static class Ollama {
        private String baseUrl = "http://127.0.0.1:11434";
        private String model = "qwen2.5:1.5b-instruct-q4_K_M";
        private Duration connectTimeout = Duration.ofSeconds(5);
        private Duration requestTimeout = Duration.ofSeconds(30);
        private String keepAlive = "-1";
        private Options options = new Options();

        public static class Options {
            private double temperature = 0.0;
            private int numCtx = 2048;
            private int numPredict = 512;
            private int numThread = 8;


            public double getTemperature() { return temperature; }
            public void setTemperature(double temperature) { this.temperature = temperature; }
            public int getNumCtx() { return numCtx; }
            public void setNumCtx(int numCtx) { this.numCtx = numCtx; }
            public int getNumPredict() { return numPredict; }
            public void setNumPredict(int numPredict) { this.numPredict = numPredict; }
            public int getNumThread() { return numThread; }
            public void setNumThread(int numThread) { this.numThread = numThread; }
        }

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public Duration getConnectTimeout() { return connectTimeout; }
        public void setConnectTimeout(Duration connectTimeout) { this.connectTimeout = connectTimeout; }
        public Duration getRequestTimeout() { return requestTimeout; }
        public void setRequestTimeout(Duration requestTimeout) { this.requestTimeout = requestTimeout; }
        public String getKeepAlive() { return keepAlive; }
        public void setKeepAlive(String keepAlive) { this.keepAlive = keepAlive; }
        public Options getOptions() { return options; }
        public void setOptions(Options options) { this.options = options; }
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public Ollama getOllama() { return ollama; }
    public void setOllama(Ollama ollama) { this.ollama = ollama; }
}