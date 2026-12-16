package com.wenyuetaluo.app;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.bytedance.sdk.openadsdk.AdSlot;
import com.bytedance.sdk.openadsdk.TTAdConstant;
import com.bytedance.sdk.openadsdk.TTAdInteractionListener;
import com.bytedance.sdk.openadsdk.TTAdLoadType;
import com.bytedance.sdk.openadsdk.TTAdManager;
import com.bytedance.sdk.openadsdk.TTAdNative;
import com.bytedance.sdk.openadsdk.TTAdSdk;
import com.bytedance.sdk.openadsdk.TTAppDownloadListener;
import com.bytedance.sdk.openadsdk.TTRewardVideoAd;

@CapacitorPlugin(name = "CsjAd")
public class CsjAdPlugin extends Plugin {
    
    private static final String TAG = "CsjAdPlugin";
    private TTAdNative mTTAdNative;
    private TTRewardVideoAd mRewardVideoAd;
    private PluginCall pendingShowCall;
    private double mLastAdRealEcpm = 0.0;
    private long mLoadStartTime = 0;
    private String mCurrentAdId = "";
    private String mHitSlotId = "";
    private String mSdkName = "";
    
    private void sendDebugLog(String tag, String message) {
        Log.d(TAG, "[" + tag + "] " + message);
        JSObject logData = new JSObject();
        logData.put("tag", tag);
        logData.put("message", message);
        logData.put("timestamp", System.currentTimeMillis());
        notifyListeners("onCsjDebugLog", logData);
    }
    
    @PluginMethod
    public void loadRewardVideoAd(PluginCall call) {
        String adId = call.getString("adId");
        mCurrentAdId = adId;
        mLoadStartTime = System.currentTimeMillis();
        mLastAdRealEcpm = 0.0;
        mHitSlotId = "";
        mSdkName = "";
        
        sendDebugLog("LOAD", "开始加载广告: " + adId);
        
        if (adId == null || adId.isEmpty()) {
            call.reject("广告ID不能为空");
            return;
        }
        
        if (!TTAdSdk.isSdkReady()) {
            call.reject("穿山甲SDK未就绪");
            return;
        }
        
        Activity activity = getActivity();
        if (activity == null) {
            call.reject("Activity 为空");
            return;
        }
        
        activity.runOnUiThread(() -> {
            try {
                TTAdManager ttAdManager = TTAdSdk.getAdManager();
                mTTAdNative = ttAdManager.createAdNative(activity.getApplicationContext());
                
                String userId = call.getString("userId");
                String extraData = call.getString("extraData");
                
                AdSlot.Builder adSlotBuilder = new AdSlot.Builder()
                        .setCodeId(adId)
                        .setAdLoadType(TTAdLoadType.LOAD)
                        .setRewardAmount(1)
                        .setRewardName("金币")
                        .setOrientation(TTAdConstant.VERTICAL);
                
                if (userId != null && !userId.isEmpty()) {
                    adSlotBuilder.setUserID(userId);
                }
                
                if (extraData != null && !extraData.isEmpty()) {
                    try {
                        java.lang.reflect.Method setExtraMethod = AdSlot.Builder.class.getMethod("setExtra", String.class);
                        setExtraMethod.invoke(adSlotBuilder, extraData);
                        sendDebugLog("LOAD", "已设置extra透传参数");
                    } catch (NoSuchMethodException e1) {
                        try {
                            java.lang.reflect.Method setCustomDataMethod = AdSlot.Builder.class.getMethod("setCustomData", String.class);
                            setCustomDataMethod.invoke(adSlotBuilder, extraData);
                            sendDebugLog("LOAD", "已设置customData透传参数");
                        } catch (NoSuchMethodException e2) {
                            try {
                                java.lang.reflect.Method setExtraObjectMethod = AdSlot.Builder.class.getMethod("setExtraObject", String.class, Object.class);
                                setExtraObjectMethod.invoke(adSlotBuilder, "GroMore_EXTRA", extraData);
                                sendDebugLog("LOAD", "已设置extraObject透传参数");
                            } catch (NoSuchMethodException e3) {
                                try {
                                    Class<?> mediationAdSlotClass = Class.forName("com.bytedance.sdk.openadsdk.mediation.MediationAdSlot");
                                    Object mediationAdSlot = mediationAdSlotClass.getDeclaredConstructor().newInstance();
                                    
                                    try {
                                        Class<?> mediationConstantClass = Class.forName("com.bytedance.sdk.openadsdk.mediation.MediationConstant");
                                        Object keyGroMoreExtra = mediationConstantClass.getField("KEY_GroMore_EXTRA").get(null);
                                        java.lang.reflect.Method setExtraObjMethod = mediationAdSlotClass.getMethod("setExtraObject", String.class, Object.class);
                                        setExtraObjMethod.invoke(mediationAdSlot, keyGroMoreExtra, extraData);
                                        sendDebugLog("LOAD", "已设置GroMore服务端奖励透传参数");
                                    } catch (Exception e4) {
                                        sendDebugLog("LOAD", "SDK版本不支持MediationConstant.KEY_GroMore_EXTRA，跳过");
                                    }
                                    
                                    java.lang.reflect.Method setMediationAdSlotMethod = AdSlot.Builder.class.getMethod("setMediationAdSlot", mediationAdSlotClass);
                                    adSlotBuilder = (AdSlot.Builder) setMediationAdSlotMethod.invoke(adSlotBuilder, mediationAdSlot);
                                    
                                } catch (Exception e4) {
                                    sendDebugLog("LOAD", "SDK版本不支持透传参数，所有方法均失败");
                                }
                            }
                        }
                    }
                }

                try {
                    java.lang.reflect.Method setExtraObjectMethod = AdSlot.Builder.class.getMethod("setExtraObject", String.class, Object.class);
                    setExtraObjectMethod.invoke(adSlotBuilder, "show_adn_load_error_detail", true);
                    sendDebugLog("LOAD", "已开启ADN加载错误详情");
                } catch (Exception e) {
                    sendDebugLog("LOAD", "设置ADN错误详情失败: " + e.getMessage());
                }

                AdSlot adSlot = adSlotBuilder.build();
                
                mTTAdNative.loadRewardVideoAd(adSlot, new TTAdNative.RewardVideoAdListener() {
                    @Override
                    public void onError(int code, String message) {
                        sendDebugLog("ERROR", "广告加载失败: code=" + code + ", msg=" + message);
                        JSObject errorResult = new JSObject();
                        errorResult.put("error", message);
                        errorResult.put("code", code);
                        notifyListeners("onAdFailed", errorResult);
                    }
                    
                    @Override
                    public void onRewardVideoAdLoad(TTRewardVideoAd ad) {
                        sendDebugLog("SUCCESS", "广告加载成功: " + mCurrentAdId);
                        mRewardVideoAd = ad;
                        dumpWaterfallInfo(ad, "onRewardVideoAdLoad");
                        setupAdListener(ad);
                        notifyListeners("onAdLoaded", new JSObject());
                    }
                    
                    @Override
                    public void onRewardVideoCached() {
                    }
                    
                    @Override
                    public void onRewardVideoCached(TTRewardVideoAd ad) {
                        sendDebugLog("SUCCESS", "广告缓存成功: " + mCurrentAdId);
                        mRewardVideoAd = ad;
                        dumpWaterfallInfo(ad, "onRewardVideoCached");
                        setupAdListener(ad);
                        notifyListeners("onVideoDownloadSuccess", new JSObject());
                    }
                });
                
                call.resolve();
                
            } catch (Exception e) {
                call.reject("加载广告异常: " + e.getMessage());
            }
        });
    }
    
    private void setupAdListener(TTRewardVideoAd ad) {
        if (ad == null) return;
        
        ad.setRewardAdInteractionListener(new TTRewardVideoAd.RewardAdInteractionListener() {
            @Override
            public void onAdShow() {
                sendDebugLog("AD", "广告开始展示");
                extractShowInfo(ad);
                notifyListeners("onAdShow", new JSObject());
            }
            
            @Override
            public void onAdVideoBarClick() {
                notifyListeners("onAdClick", new JSObject());
            }
            
            @Override
            public void onAdClose() {
                sendDebugLog("AD", "广告关闭");
                notifyListeners("onAdClose", new JSObject());
                
                if (pendingShowCall != null) {
                    JSObject result = new JSObject();
                    result.put("rewardVerify", false);
                    result.put("ecpm", mLastAdRealEcpm);
                    result.put("slotId", mHitSlotId);
                    result.put("adn", mSdkName);
                    pendingShowCall.resolve(result);
                    pendingShowCall = null;
                }
                
                mRewardVideoAd = null;
            }
            
            @Override
            public void onVideoComplete() {
            }
            
            @Override
            public void onVideoError() {
                notifyListeners("onVideoDownloadFailed", new JSObject());
            }
            
            @Override
            public void onRewardVerify(boolean rewardVerify, int rewardAmount, String rewardName, int errorCode, String errorMsg) {
            }
            
            @Override
            public void onRewardArrived(boolean isRewardValid, int rewardType, Bundle extraInfo) {
                sendDebugLog("REWARD", "获得奖励: isRewardValid=" + isRewardValid + ", ECPM=" + mLastAdRealEcpm);
                
                JSObject result = new JSObject();
                result.put("rewardVerify", isRewardValid);
                
                if (extraInfo != null) {
                    result.put("rewardAmount", extraInfo.getInt("reward_amount", 1));
                    result.put("rewardName", extraInfo.getString("reward_name", "金币"));
                }
                
                result.put("ecpm", mLastAdRealEcpm);
                result.put("slotId", mHitSlotId);
                result.put("adn", mSdkName);
                
                notifyListeners("onRewardVerify", result);
                
                if (pendingShowCall != null) {
                    pendingShowCall.resolve(result);
                    pendingShowCall = null;
                }
                
                mLastAdRealEcpm = 0.0;
                mHitSlotId = "";
                mSdkName = "";
            }
            
            @Override
            public void onSkippedVideo() {
                sendDebugLog("AD", "用户跳过广告");
                notifyListeners("onSkippedVideo", new JSObject());
            }
        });
        
        ad.setDownloadListener(new TTAppDownloadListener() {
            @Override
            public void onIdle() {}
            @Override
            public void onDownloadActive(long totalBytes, long currBytes, String fileName, String appName) {}
            @Override
            public void onDownloadPaused(long totalBytes, long currBytes, String fileName, String appName) {}
            @Override
            public void onDownloadFailed(long totalBytes, long currBytes, String fileName, String appName) {}
            @Override
            public void onDownloadFinished(long totalBytes, String fileName, String appName) {}
            @Override
            public void onInstalled(String fileName, String appName) {}
        });
    }
    
    /**
     * GroMore 原生预缓存接口
     * 文档参考：https://www.csjplatform.com/supportcenter/28655
     * GroMore 内部会在合适时机自动跑 waterfall，把最快返回的 ADN 视频缓存好
     */
    @PluginMethod
    public void preloadRewardVideoAd(PluginCall call) {
        try {
            String adIdsStr = call.getString("adIds");
            sendDebugLog("PRELOAD", "GroMore 原生预缓存触发: adIds=" + adIdsStr);
            
            if (adIdsStr == null || adIdsStr.isEmpty()) {
                call.resolve();
                return;
            }
            
            java.util.List<String> ritList = new java.util.ArrayList<>();
            for (String id : adIdsStr.split(",")) {
                ritList.add(id.trim());
            }
            
            // 用反射调 GroMore preload API（兼容不同版本包名）
            // MediationPreloadRequestInfo preloadInfo = new MediationPreloadRequestInfo(AdSlot.TYPE_REWARD_VIDEO, new AdSlot.Builder().build(), ritList);
            // TTAdSdk.preload(Collections.singletonList(preloadInfo));
            
            AdSlot rewardAdSlot = new AdSlot.Builder().build();
            
            Object preloadInfo = null;
            Class<?> preloadInfoClass = null;
            
            // 尝试多个可能的类路径
            String[] classPaths = {
                "com.bytedance.sdk.openadsdk.mediation.IMediationPreloadRequestInfo",
                "com.bytedance.sdk.openadsdk.mediation.MediationPreloadRequestInfo",
                "com.bytedance.sdk.openadsdk.mediation.load.IMediationPreloadRequestInfo",
                "com.bytedance.sdk.openadsdk.mediation.load.MediationPreloadRequestInfo"
            };
            
            for (String path : classPaths) {
                try {
                    preloadInfoClass = Class.forName(path);
                    sendDebugLog("PRELOAD", "找到 preload 类: " + path);
                    break;
                } catch (ClassNotFoundException ignored) {}
            }
            
            if (preloadInfoClass == null) {
                sendDebugLog("PRELOAD", "❌ 未找到 GroMore preload 接口（SDK 版本不支持）");
                call.resolve();
                return;
            }
            
            // 查找 IMediationPreloadRequestInfo 的实现类
            Class<?> implClass = null;
            Class<?>[] candidates = preloadInfoClass.getClasses();
            for (Class<?> c : candidates) {
                if (!c.isInterface()) {
                    implClass = c;
                    break;
                }
            }
            if (implClass == null) {
                // 尝试直接实例化接口（部分 SDK 用静态工厂）
                implClass = preloadInfoClass;
            }
            
            // 构造函数：MediationPreloadRequestInfo(int adType, AdSlot adSlot, List<String> ritIds)
            Object instance = null;
            for (java.lang.reflect.Constructor<?> c : implClass.getConstructors()) {
                if (c.getParameterCount() == 3) {
                    try {
                        instance = c.newInstance(AdSlot.TYPE_REWARD_VIDEO, rewardAdSlot, ritList);
                        break;
                    } catch (Exception ignored) {}
                }
            }
            
            if (instance == null) {
                // 兜底：尝试 MediationPreloadRequestInfo 的两个参数构造
                for (java.lang.reflect.Constructor<?> c : implClass.getConstructors()) {
                    if (c.getParameterCount() == 2) {
                        try {
                            instance = c.newInstance(rewardAdSlot, ritList);
                            break;
                        } catch (Exception ignored) {}
                    }
                }
            }
            
            if (instance == null) {
                sendDebugLog("PRELOAD", "❌ 无法构造 preloadInfo 实例");
                call.resolve();
                return;
            }
            
            java.util.List<Object> requestList = new java.util.ArrayList<>();
            requestList.add(instance);
            
            // TTAdSdk.preload(List<IMediationPreloadRequestInfo>)
            try {
                java.lang.reflect.Method preloadMethod = TTAdSdk.class.getMethod("preload", java.util.List.class);
                preloadMethod.invoke(null, requestList);
                sendDebugLog("PRELOAD", "✅ GroMore 原生预缓存已触发: " + ritList);
            } catch (NoSuchMethodException e) {
                // 有些 SDK 版本把 preload 放在其他类上
                try {
                    java.lang.reflect.Method preloadMethod = TTAdSdk.class.getMethod("mediationPreloadAds", java.util.List.class);
                    preloadMethod.invoke(null, requestList);
                    sendDebugLog("PRELOAD", "✅ GroMore mediationPreloadAds 已触发");
                } catch (Exception e2) {
                    sendDebugLog("PRELOAD", "❌ 未找到 TTAdSdk.preload 方法: " + e2.getMessage());
                }
            } catch (Exception e) {
                sendDebugLog("PRELOAD", "❌ 调用 preload 异常: " + e.getMessage());
            }
            
            call.resolve();
            
        } catch (Exception e) {
            sendDebugLog("PRELOAD", "❌ preloadRewardVideoAd 整体异常: " + e.getMessage());
            call.resolve(); // preload 是辅助功能，失败不应该 reject 前端
        }
    }

    private void extractShowInfo(TTRewardVideoAd ad) {
        try {
            Object mediationManager = ad.getClass().getMethod("getMediationManager").invoke(ad);
            if (mediationManager != null) {
                Object showEcpmObj = null;
                
                try {
                    showEcpmObj = mediationManager.getClass().getMethod("getShowEcpm").invoke(mediationManager);
                } catch (NoSuchMethodException e) {
                    try {
                        showEcpmObj = mediationManager.getClass().getMethod("getLoadEcpm").invoke(mediationManager);
                    } catch (NoSuchMethodException e2) {
                        try {
                            showEcpmObj = mediationManager.getClass().getMethod("getEcpm").invoke(mediationManager);
                        } catch (NoSuchMethodException e3) {
                            sendDebugLog("ECPM", "未找到ECPM相关方法");
                        }
                    }
                }
                
                if (showEcpmObj != null) {
                    try {
                        Object ecpmVal = showEcpmObj.getClass().getMethod("getEcpm").invoke(showEcpmObj);
                        if (ecpmVal != null) {
                            if (ecpmVal instanceof Double) {
                                mLastAdRealEcpm = (Double) ecpmVal;
                            } else if (ecpmVal instanceof Integer) {
                                mLastAdRealEcpm = ((Integer) ecpmVal).doubleValue();
                            } else if (ecpmVal instanceof Long) {
                                mLastAdRealEcpm = ((Long) ecpmVal).doubleValue();
                            } else if (ecpmVal instanceof Float) {
                                mLastAdRealEcpm = ((Float) ecpmVal).doubleValue();
                            } else {
                                mLastAdRealEcpm = Double.parseDouble(ecpmVal.toString());
                            }
                            mLastAdRealEcpm = mLastAdRealEcpm / 100.0;
                        }
                    } catch (Exception e) {
                        sendDebugLog("ECPM", "获取Ecpm值失败: " + e.getMessage());
                    }
                    
                    try {
                        Object sdkName = showEcpmObj.getClass().getMethod("getSdkName").invoke(showEcpmObj);
                        mSdkName = sdkName != null ? sdkName.toString() : "";
                    } catch (Exception e) {
                    }
                    
                    try {
                        Object slotId = showEcpmObj.getClass().getMethod("getSlotId").invoke(showEcpmObj);
                        mHitSlotId = slotId != null ? slotId.toString() : "";
                    } catch (Exception e) {
                    }
                }
            }
        } catch (Exception e) {
            sendDebugLog("ECPM", "获取展示信息失败: " + e.getMessage());
        }
        
        sendDebugLog("ECPM", "ECPM=" + mLastAdRealEcpm + ", slotId=" + mHitSlotId + ", adn=" + mSdkName);
    }

    /**
     * 【GroMore 瀑布流层级 dump】
     * 反射获取 MediationManager，打印瀑布流每个 ADN 层级的加载详情：
     *   - SDK 名称（gdt/bytedance/baidu/ks/sigmob 等）
     *   - 该层级 slotId
     *   - 是否加载成功
     *   - eCPM
     *   - 错误码/错误信息（失败时）
     *   - 耗时
     */
    private void dumpWaterfallInfo(TTRewardVideoAd ad, String stage) {
        try {
            Object mediationManager = ad.getClass().getMethod("getMediationManager").invoke(ad);
            if (mediationManager == null) {
                sendDebugLog("WATERFALL", stage + " — MediationManager 为 null（非 GroMore 聚合广告）");
                return;
            }

            StringBuilder sb = new StringBuilder();
            sb.append(stage).append(" — 瀑布流层级详情:\n");

            // 尝试多种可能的方法名获取层级列表
            Object waterfallList = null;
            String[] listMethodNames = {
                // 真实 API（从用户 dump 发现）
                "getAdLoadInfo", "getCacheList",
                // 猜测的方法名（兼容其他 GroMore 版本）
                "getMediationResult", "getLoadResult", "getMediationAdInfoList",
                "getWaterfallInfo", "getAllMediationInfo", "getMediationLoadResult",
                "getAdInfoList", "getRitListResult"
            };
            for (String methodName : listMethodNames) {
                try {
                    java.lang.reflect.Method m = mediationManager.getClass().getMethod(methodName);
                    Object result = m.invoke(mediationManager);
                    if (result instanceof java.util.List && !((java.util.List<?>) result).isEmpty()) {
                        waterfallList = result;
                        sb.append("  通过 ").append(methodName).append(" 获取到 ").append(((java.util.List<?>) result).size()).append(" 个层级\n");
                        break;
                    } else if (result != null) {
                        // 返回的不是 List，可能是一个包装对象，尝试在里面找 List 字段
                        java.lang.reflect.Field[] fields = result.getClass().getDeclaredFields();
                        for (java.lang.reflect.Field f : fields) {
                            if (java.util.List.class.isAssignableFrom(f.getType())) {
                                f.setAccessible(true);
                                Object innerList = f.get(result);
                                if (innerList instanceof java.util.List && !((java.util.List<?>) innerList).isEmpty()) {
                                    waterfallList = innerList;
                                    sb.append("  通过 ").append(methodName).append(" → ").append(f.getName()).append(" 获取到 ").append(((java.util.List<?>) innerList).size()).append(" 个层级\n");
                                    break;
                                }
                            }
                        }
                        if (waterfallList != null) break;
                    }
                } catch (NoSuchMethodException ignored) {
                } catch (Exception e) {
                    sb.append("  方法 ").append(methodName).append(" 调用异常: ").append(e.getMessage()).append("\n");
                }
            }

            if (waterfallList == null) {
                // 兜底：直接 dump MediationManager 的所有方法名，方便后续排查
                sb.append("  未找到层级列表，尝试 dump MediationManager 可用方法:\n");
                for (java.lang.reflect.Method m : mediationManager.getClass().getDeclaredMethods()) {
                    sb.append("    - ").append(m.getName()).append("(");
                    Class<?>[] pts = m.getParameterTypes();
                    for (int i = 0; i < pts.length; i++) {
                        if (i > 0) sb.append(", ");
                        sb.append(pts[i].getSimpleName());
                    }
                    sb.append("): ").append(m.getReturnType().getSimpleName()).append("\n");
                }
                sendDebugLog("WATERFALL", sb.toString());
                return;
            }

            // 遍历每个层级，尝试取关键字段
            java.util.List<?> list = (java.util.List<?>) waterfallList;
            sb.append("═══════════════════════════════════════════════\n");
            for (int i = 0; i < list.size(); i++) {
                Object level = list.get(i);
                sb.append("  [").append(i + 1).append("] ");
                dumpLevelInfo(sb, level);
                sb.append("\n");
                // 兜底 dump：把 level 对象所有 getter + 所有字段全打出来
                try {
                    sb.append("     ↳ level对象方法: ");
                    for (java.lang.reflect.Method m : level.getClass().getDeclaredMethods()) {
                        if (m.getParameterTypes().length == 0) {
                            sb.append(m.getName()).append("(");
                            Class<?>[] pts = m.getParameterTypes();
                            for (int j = 0; j < pts.length; j++) {
                                if (j > 0) sb.append(", ");
                                sb.append(pts[j].getSimpleName());
                            }
                            sb.append(")=");
                            try {
                                Object val = m.invoke(level);
                                sb.append(val);
                            } catch (Exception e) {
                                sb.append("?");
                            }
                            sb.append("; ");
                        }
                    }
                    sb.append("\n     ↳ level对象字段: ");
                    for (java.lang.reflect.Field f : level.getClass().getDeclaredFields()) {
                        f.setAccessible(true);
                        sb.append(f.getName()).append("=");
                        try {
                            sb.append(f.get(level));
                        } catch (Exception e) {
                            sb.append("?");
                        }
                        sb.append(", ");
                    }
                } catch (Exception e) {
                    sb.append("     dump level 异常: ").append(e.getMessage());
                }
                sb.append("\n");
            }
            sb.append("═══════════════════════════════════════════════");
            sendDebugLog("WATERFALL", sb.toString());

        } catch (Exception e) {
            sendDebugLog("WATERFALL", stage + " — dumpWaterfallInfo 异常: " + e.getMessage());
        }
    }

    private void dumpLevelInfo(StringBuilder sb, Object level) {
        try {
            // 字段名 → 可能的 getter 方法名
            String[][] fieldMappings = {
                {"SDK", "sdkName", "getSdkName", "getAdnName", "getNetworkName", "getAdSourceName"},
                {"slotId", "slotId", "getSlotId", "getRitId", "getCodeId", "getAdSlotId"},
                {"成功", "success", "isSuccess", "isLoadSuccess", "isValid", "isHit"},
                {"ecpm", "ecpm", "getEcpm", "getAdLevelEcpm", "getShowEcpm", "getLoadEcpm"},
                {"errorCode", "errorCode", "getErrorCode", "getLoadErrorCode", "getCode"},
                {"errorMsg", "errorMsg", "getErrorMsg", "getErrorMessage", "getMessage"},
                {"耗时ms", "duration", "getDuration", "getLoadDuration", "getTimeCost", "getConsumeTime"},
                {"price", "price", "getPrice", "getBidPrice", "getBidAmount"},
            };

            for (String[] mapping : fieldMappings) {
                String label = mapping[0];
                for (int j = 1; j < mapping.length; j++) {
                    String methodName = mapping[j];
                    try {
                        java.lang.reflect.Method m = level.getClass().getMethod(methodName);
                        Object val = m.invoke(level);
                        if (val != null) {
                            sb.append(label).append("=");
                            if ("ecpm".equals(label.toLowerCase()) || "价格".equals(label)) {
                                // eCPM 可能是对象，再 getEcpm
                                try {
                                    Object ecpmVal = val.getClass().getMethod("getEcpm").invoke(val);
                                    if (ecpmVal != null) val = ecpmVal;
                                } catch (Exception ignored) {}
                            }
                            sb.append(val);
                            break;
                        }
                    } catch (NoSuchMethodException ignored) {
                    } catch (Exception ignored) {}
                }
                sb.append(", ");
            }
        } catch (Exception e) {
            sb.append("dumpLevelInfo 异常: ").append(e.getMessage());
        }
    }
    
    @PluginMethod
    public void showRewardVideoAd(PluginCall call) {
        Activity activity = getActivity();
        if (activity == null) {
            call.reject("Activity 为空");
            return;
        }
        
        if (mRewardVideoAd == null) {
            call.reject("广告未加载");
            return;
        }
        
        activity.runOnUiThread(() -> {
            try {
                pendingShowCall = call;
                mRewardVideoAd.showRewardVideoAd(activity);
            } catch (Exception e) {
                call.reject("展示广告异常: " + e.getMessage());
                pendingShowCall = null;
                mRewardVideoAd = null;
            }
        });
    }
    
    @PluginMethod
    public void isReady(PluginCall call) {
        boolean ready = mRewardVideoAd != null;
        JSObject result = new JSObject();
        result.put("ready", ready);
        call.resolve(result);
    }
    
    @PluginMethod
    public void isSdkReady(PluginCall call) {
        boolean ready = TTAdSdk.isSdkReady();
        JSObject result = new JSObject();
        result.put("ready", ready);
        call.resolve(result);
    }
}
