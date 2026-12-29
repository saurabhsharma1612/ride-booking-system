# Ride Booking for Android

An Android app for trying out the ride booking backend from a phone. Riders can sign up, log in, see the fare before requesting a ride, get the OTP, and cancel. Drivers can go online, accept or decline requests, start a ride with the OTP and end it. Both have a map, ratings, a ride history and a wallet.

It needs Android 8 or newer. The backend has to run on a PC that is on the same Wi-Fi as the phone.

## Put the app on your phone

**Without installing anything on your PC**

1. On GitHub, open **Actions**, then **Android app**, and choose the newest run with a green tick.
2. Under **Artifacts**, download **ride-booking-app** and unzip it. You need to be logged in to GitHub.
3. Send `app-debug.apk` to your phone, for example through Google Drive or a USB cable, and open it there.
4. Android asks you to allow installs from the app you opened it with. Allow it, go back, and tap **Install**. If Play Protect warns you about an unknown developer, choose to install anyway.

**With Android Studio**

Open the `android` folder as a project, connect the phone with USB debugging on, and press **Run**. Use the newest Android Studio, because older ones can't open the project.

## Connect it to your backend

1. Start the backend on your PC with the `dev` profile, as described in the [main README](../README.md). It has to be reachable on port 8080.
2. Find your PC's address. In PowerShell, run `ipconfig` and look for **IPv4 Address** under your Wi-Fi adapter, for example `192.168.1.5`.
3. In the app, enter that address and tap **Connect**.

If it can't connect, open `http://192.168.1.5:8080/rider/profile` with your own address in the phone's browser. An "access denied" or 403 page means that the backend can be reached, so check the address typed in the app. If the page doesn't load:

- Check that the phone is on the same Wi-Fi, and not on mobile data or a guest network.
- Let the backend through Windows Firewall. In PowerShell opened as administrator:

  ```powershell
  New-NetFirewallRule -DisplayName "Ride booking backend" -Direction Inbound -Protocol TCP -LocalPort 8080 -Action Allow -Profile Private
  ```

  This covers networks that Windows has set to **Private**. You can check that in the Wi-Fi network's properties in Windows Settings.
- If the backend runs in Docker, run `docker ps` and look at its ports. `127.0.0.1:8080->8080/tcp` means that only the PC itself can reach it. Create the container again with `-p 8080:8080` instead of `-p 127.0.0.1:8080:8080`. To keep the container as it is, forward the port in PowerShell opened as administrator, with your PC's own address:

  ```powershell
  netsh interface portproxy add v4tov4 listenaddress=192.168.1.5 listenport=8080 connectaddress=127.0.0.1 connectport=8080
  ```

- Your PC's address can change after a restart. Tap **Change** next to the server address on the login screen to enter the new one.

In the Android emulator on the same PC, the address is `10.0.2.2`.

For a backend [on the internet](../deploy/README.md), enter its full address, starting with `https://`.

## Try a full ride on one phone

1. On the login screen, tap **Test driver**. If it shows as offline, tap **Go online**.
2. Tap **Account**, then **Add another account**, and tap **Test rider**.
3. Choose **MG Road** as the pickup and **Koramangala** as the drop-off. The estimated fare appears. Tap **Request ride**.
4. Tap **Account**, then **Switch to Test Driver**, and accept the request within 2 minutes.
5. Switch to the rider to see the code, then back to the driver to enter it and start the ride.
6. Tap **End ride**. Both accounts show the fare and can rate each other.

To see the driver move on the rider's map, tap **Update** next to **Your location** on the driver's side during the ride and choose another place. This needs a backend with [live updates](../README.md#live-updates).

With two phones, or a phone and an emulator, log in as the rider on one and the driver on the other.

To use your own accounts, sign up twice. In one of them, tap **Account**, then **Become a driver**, and choose a location within 10 km of the pickup. Nobody is offered their own request.

## Good to know

- Several accounts can stay logged in. **Account** at the top switches between them. An account stays logged in until you log out or don't open it for 30 days.
- Admin accounts only work through the [API](../README.md#admin), not in the app.
- The quick choices for pickup and drop-off are in Bengaluru, because the backend's test driver is there. A driver is only found within 10 km of the pickup.
- **Follow this phone's location** on the driver's side sends the phone's real position while the app is open. Leave it off to test with places in Bengaluru, because riders only find drivers within 10 km.
- With live updates, changes show up at once. With a backend that doesn't have them, the app checks every 3 seconds and the rider's map leaves out the driver.
- There are no notifications, so keep the app open to see new requests.
- Map images come from OpenStreetMap, so the phone needs internet access for them. Its public server is meant for light use, so use a paid or own map server before giving the app to many people.
- Times in the history and wallet are on the backend's clock. In Docker that is usually UTC, which is 5 hours 30 minutes behind India.
- The fare is an estimate until the ride is requested. If the app says it couldn't get the fare, the backend may be older than the app. Rides can still be requested.
- Traffic to the backend is not encrypted, and builds are signed with the test key in this folder. Both are only meant for testing.

## Development

The app is written in Kotlin with Jetpack Compose. Run these commands in this folder, and use `gradlew.bat` on Windows:

```bash
./gradlew assembleDebug       # builds app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest   # runs the tests, no phone needed
```

`EndToEndTest` uses the real screens against a running backend. It is skipped unless `RIDE_BACKEND` holds the backend's address, such as `127.0.0.1:8080`. Use a development database, because it creates rides.
