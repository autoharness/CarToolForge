/*
 * Copyright (c) The CarToolForge Authors.
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */

package org.autoharness.cartool.stuballowlist;

import android.Manifest;
import android.annotation.NonNull;
import android.annotation.Nullable;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SignedPackage;
import android.content.pm.SignedPackageWithMetadata;
import android.content.pm.SigningInfo;
import android.os.Bundle;
import android.os.allowlist.AllowlistManager;
import android.os.allowlist.AllowlistProviderService;
import android.os.allowlist.AllowlistRequest;
import android.os.allowlist.AllowlistResponse;
import android.os.allowlist.SignedPackageMultiMap;
import android.os.allowlist.SignedPackageWithMetadataMultiMap;
import android.util.ArrayMap;
import android.util.Log;
import android.util.PackageUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Stub implementation of AllowlistProviderService to authorize appfunctions.
 * This service is mainly intended for debugging.
 */
public class CarToolForgeStubAllowlistService extends AllowlistProviderService {
    private static final String TAG = "CarToolForgeAllowlist";

    @Override
    @NonNull
    public AllowlistResponse onQueryAllowlist(@NonNull AllowlistRequest request) {
        Log.i(TAG, "onQueryAllowlist: request=" + request);

        int allowlistId = request.getAllowlistId();
        Bundle responseData = new Bundle();

        if (allowlistId == AllowlistManager.ALLOWLIST_ID_APP_FUNCTION) {
            ArrayList<SignedPackage> filterPackages = request.getData().getParcelableArrayList(
                    AllowlistManager.REQUEST_KEY_FILTER_PACKAGES, SignedPackage.class);
            ArrayList<SignedPackage> filterTargets = request.getData().getParcelableArrayList(
                    AllowlistManager.REQUEST_KEY_FILTER_TARGETS, SignedPackage.class);

            Log.i(TAG, "AppFunction query - FILTER_PACKAGES: " + filterPackages);
            Log.i(TAG, "AppFunction query - FILTER_TARGETS: " + filterTargets);

            List<SignedPackage> agents = (filterPackages != null && !filterPackages.isEmpty())
                    ? filterPackages
                    : getInstalledAppFunctionAgents();

            // Allow all agent applications to invoke any appfunctions.
            Map<SignedPackage, List<SignedPackage>> allowedAgentsAndTargets = new ArrayMap<>();
            Map<SignedPackageWithMetadata, List<SignedPackageWithMetadata>>
                    allowedAgentsAndTargetsV2 = new ArrayMap<>();

            List<SignedPackage> allowedTargets = List.of(new SignedPackage("*", null));
            List<SignedPackageWithMetadata> allowedTargetsV2 = List.of(
                    new SignedPackageWithMetadata(new SignedPackage("*", null), Bundle.EMPTY));
            Bundle downloadedAgentMetadata = new Bundle();
            downloadedAgentMetadata.putBoolean(
                    AllowlistManager.METADATA_KEY_APP_FUNCTION_TYPE_DOWNLOADED, true);

            for (SignedPackage agent : agents) {
                allowedAgentsAndTargets.put(agent, allowedTargets);
                allowedAgentsAndTargetsV2.put(
                        new SignedPackageWithMetadata(agent, downloadedAgentMetadata),
                        allowedTargetsV2);
            }

            responseData.putParcelable(
                    AllowlistManager.RESPONSE_KEY_ALLOWED_PACKAGE_MULTI_MAP,
                    new SignedPackageMultiMap(allowedAgentsAndTargets));
            responseData.putParcelable(
                    AllowlistManager.RESPONSE_KEY_ALLOWED_PACKAGE_WITH_METADATA_MULTI_MAP,
                    new SignedPackageWithMetadataMultiMap(allowedAgentsAndTargetsV2));

        } else {
            Log.w(TAG, "Unhandled allowlist ID: " + allowlistId);
        }

        return new AllowlistResponse(AllowlistManager.RESPONSE_STATUS_SUCCESS, responseData);
    }

    @NonNull
    private List<SignedPackage> getInstalledAppFunctionAgents() {
        List<SignedPackage> agents = new ArrayList<>();
        PackageManager pm = getPackageManager();
        List<PackageInfo> packages = pm.getPackagesHoldingPermissions(
                new String[]{Manifest.permission.EXECUTE_APP_FUNCTIONS},
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES));
        for (PackageInfo packageInfo : packages) {
            SignedPackage signedPackage = toSignedPackage(packageInfo);
            if (signedPackage != null) {
                agents.add(signedPackage);
            }
        }
        Log.i(TAG, "Enumerated " + agents.size() + " EXECUTE_APP_FUNCTIONS agents");
        return agents;
    }

    @Nullable
    private static SignedPackage toSignedPackage(@NonNull PackageInfo packageInfo) {
        SigningInfo signingInfo = packageInfo.signingInfo;
        if (signingInfo == null) {
            return null;
        }
        Signature[] histories = signingInfo.getSigningCertificateHistory();
        if (histories == null || histories.length == 0) {
            return null;
        }
        List<byte[]> digests = new ArrayList<>(histories.length);
        for (Signature signature : histories) {
            digests.add(PackageUtils.computeSha256DigestBytes(signature.toByteArray()));
        }
        return SignedPackage.createWithCertificateDigestHistory(packageInfo.packageName, digests);
    }
}
