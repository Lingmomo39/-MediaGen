package com.example.mediagen

/** 常见服务商预设：地址 + 常用模型候选（仅作快捷选择，拉取模型后以列表为准）。 */
data class Preset(val name: String, val base: String, val models: List<String> = emptyList())

val PRESETS = listOf(
    Preset("OpenAI", "https://api.openai.com/v1", listOf("gpt-image-1", "dall-e-3", "sora-2")),
    Preset("智谱", "https://open.bigmodel.cn/api/paas/v4", listOf("cogview-3-flash", "cogview-4", "glm-image")),
    Preset("阿里百炼", "https://dashscope.aliyuncs.com/compatible-mode/v1"),
    Preset("火山方舟", "https://ark.cn-beijing.volces.com/api/v3", listOf("doubao-seedream-3-0-t2i-250415")),
    Preset("硅基流动", "https://api.siliconflow.cn/v1",
        listOf("Kwai-Kolors/Kolors", "black-forest-labs/FLUX.1-schnell", "Qwen/Qwen-Image")),
    Preset("DeepSeek", "https://api.deepseek.com/v1"),
    Preset("Kimi", "https://api.moonshot.cn/v1"),
    Preset("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", listOf("imagen-3.0-generate-002")),
    Preset("xAI", "https://api.x.ai/v1", listOf("grok-2-image")),
    Preset("OpenRouter", "https://openrouter.ai/api/v1"),
    Preset("Together", "https://api.together.xyz/v1", listOf("black-forest-labs/FLUX.1-schnell")),
    Preset("Mistral", "https://api.mistral.ai/v1"),
    Preset("自定义", "")
)
